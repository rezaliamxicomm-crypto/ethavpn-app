package libv2ray

import (
	"bytes"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"runtime"
	"strconv"
	"strings"
	"testing"
	"time"

	core "github.com/xtls/xray-core/core"
	corestats "github.com/xtls/xray-core/features/stats"
	coreserial "github.com/xtls/xray-core/infra/conf/serial"
)

// A throw-away core with two live outbounds and one dead: the forced-outbound measurement tells them apart, and the
// result keeps the order asked for.
func TestMeasureOutboundsInTellsALiveLineFromADeadOne(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { w.WriteHeader(http.StatusNoContent) }))
	defer srv.Close()
	config := `{
	  "log": {"loglevel": "warning"},
	  "inbounds": [{"tag": "socks", "protocol": "socks", "listen": "127.0.0.1", "port": 0}],
	  "outbounds": [
	    {"tag": "line-a", "protocol": "freedom"},
	    {"tag": "line-b", "protocol": "blackhole"},
	    {"tag": "line-c", "protocol": "freedom"}
	  ],
	  "routing": {"balancers": [{"tag": "auto", "selector": ["line-"], "strategy": {"type": "random"}}],
	              "rules": [{"type": "field", "network": "tcp,udp", "balancerTag": "auto"}]}
	}`
	out, err := MeasureOutboundsIn(config, "line-a, line-b,line-c,", srv.URL+"/generate_204", 3000, 2)
	if err != nil {
		t.Fatal(err)
	}
	parts := strings.Split(out, ";")
	if len(parts) != 3 || !strings.HasPrefix(parts[0], "line-a=") || !strings.HasPrefix(parts[1], "line-b=") || !strings.HasPrefix(parts[2], "line-c=") {
		t.Fatalf("order or shape: %q", out)
	}
	if parts[1] != "line-b=-1/-1" {
		t.Fatalf("the blackhole should have failed cold and warm: %q", out)
	}
	for _, p := range []string{parts[0], parts[2]} {
		pair := strings.SplitN(p[len("line-x="):], "/", 2)
		if len(pair) != 2 {
			t.Fatalf("a result is warm/cold: %q", out)
		}
		for _, v := range pair {
			n, err := strconv.ParseInt(v, 10, 64)
			if err != nil || n < 0 {
				t.Fatalf("a freedom outbound should have answered cold and warm: %q", out)
			}
		}
	}
}

// Phase two does not wait for a line that cannot connect: with one line that hangs (every connection sent to a listener
// that never answers) beside a live one and a 3-second window, the live line's warm read is in by the 2.5-second grace,
// and the whole call ends with the hanging line's timeout, not before and not long after.
func TestMeasureOutboundsDoesNotHoldTheLiveLinesForADeadOne(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { w.WriteHeader(http.StatusNoContent) }))
	defer srv.Close()
	tarpit, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer tarpit.Close()
	go func() { // accepts and holds every connection, answering nothing
		for {
			c, err := tarpit.Accept()
			if err != nil {
				return
			}
			go func(c net.Conn) { defer c.Close(); _, _ = io.Copy(io.Discard, c) }(c)
		}
	}()
	config := `{
	  "log": {"loglevel": "warning"},
	  "inbounds": [{"tag": "socks", "protocol": "socks", "listen": "127.0.0.1", "port": 0}],
	  "outbounds": [
	    {"tag": "line-a", "protocol": "freedom"},
	    {"tag": "line-b", "protocol": "freedom", "settings": {"redirect": "` + tarpit.Addr().String() + `"}}
	  ]
	}`
	start := time.Now()
	out, err := MeasureOutboundsIn(config, "line-a,line-b", srv.URL+"/generate_204", 3000, 0)
	if err != nil {
		t.Fatal(err)
	}
	took := time.Since(start)
	if took < 2500*time.Millisecond || took > 4500*time.Millisecond {
		t.Fatalf("the call should end with the dead line's window, not before or long after: %v (%q)", took, out)
	}
	parts := strings.Split(out, ";")
	if len(parts) != 2 || parts[1] != "line-b=-1/-1" || strings.HasPrefix(parts[0], "line-a=-1") {
		t.Fatalf("shape: %q", out)
	}
}

func TestSplitTags(t *testing.T) {
	got := splitTags(" a, b ,,c,")
	if len(got) != 3 || got[0] != "a" || got[1] != "b" || got[2] != "c" {
		t.Fatalf("%v", got)
	}
	if len(splitTags("")) != 0 {
		t.Fatal("empty")
	}
}

// The pull (2.1.2): through a live line every byte of a 64-KB range comes and the result says so (f); through a line whose
// server answers the headers and then nothing, the pull ends at the idle window with what came (i); through a slow one the
// window runs out with bytes still coming (w); through a blackhole it ends with nothing (e).
func TestPullInCountsWhatCameAndEndsWhenNothingComes(t *testing.T) {
	blob := bytes.Repeat([]byte("x"), 256*1024)
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/blob":
			http.ServeContent(w, r, "blob", time.Time{}, bytes.NewReader(blob))
		case "/stall":
			w.Header().Set("Content-Length", "65536")
			w.WriteHeader(http.StatusOK)
			w.Write(bytes.Repeat([]byte("y"), 16*1024))
			if f, ok := w.(http.Flusher); ok {
				f.Flush()
			}
			select {
			case <-r.Context().Done():
			case <-time.After(6 * time.Second):
			}
		case "/slow": // 4 KB every 300 ms: about 13 KB/s, far under the 64 KB the pull asks within 2 s
			w.Header().Set("Content-Length", "65536")
			w.WriteHeader(http.StatusOK)
			for i := 0; i < 16; i++ {
				if _, err := w.Write(bytes.Repeat([]byte("z"), 4*1024)); err != nil {
					return
				}
				if f, ok := w.(http.Flusher); ok {
					f.Flush()
				}
				select {
				case <-r.Context().Done():
					return
				case <-time.After(300 * time.Millisecond):
				}
			}
		}
	}))
	defer srv.Close()
	config := `{
	  "log": {"loglevel": "warning"},
	  "outbounds": [{"tag": "line-a", "protocol": "freedom"}, {"tag": "line-b", "protocol": "blackhole"}]
	}`
	out, err := PullIn(config, "line-a", srv.URL+"/blob", 64, 5000, 1000)
	if err != nil {
		t.Fatal(err)
	}
	got, ms, end := parsePull(t, out)
	if got != 64 || ms < 0 || ms > 4000 || end != "f" {
		t.Fatalf("a live line should have carried the whole range: %q", out)
	}
	start := time.Now()
	out, err = PullIn(config, "line-a", srv.URL+"/stall", 64, 5000, 1000)
	if err != nil {
		t.Fatal(err)
	}
	got, ms, end = parsePull(t, out)
	took := time.Since(start)
	if got != 16 || end != "i" || took < 900*time.Millisecond || took > 3000*time.Millisecond {
		t.Fatalf("a stalling line should have ended at the idle window with the 16 KB that came: %q after %v", out, took)
	}
	start = time.Now()
	out, err = PullIn(config, "line-a", srv.URL+"/slow", 64, 2000, 1000)
	if err != nil {
		t.Fatal(err)
	}
	got, _, end = parsePull(t, out)
	took = time.Since(start)
	if end != "w" || got < 8 || got >= 64 || took < 1800*time.Millisecond || took > 4000*time.Millisecond {
		t.Fatalf("a slow line should have ended at the window with bytes still coming: %q after %v", out, took)
	}
	out, err = PullIn(config, "line-b", srv.URL+"/blob", 64, 3000, 1000)
	if err != nil {
		t.Fatal(err)
	}
	if got, _, end = parsePull(t, out); got != 0 || end != "e" {
		t.Fatalf("a blackhole should have carried nothing and answered nothing: %q", out)
	}
}

func parsePull(t *testing.T, out string) (int64, int64, string) {
	t.Helper()
	parts := strings.SplitN(out, "/", 3)
	if len(parts) != 3 {
		t.Fatalf("a pull's result is got/ms/end: %q", out)
	}
	got, err1 := strconv.ParseInt(parts[0], 10, 64)
	ms, err2 := strconv.ParseInt(parts[1], 10, 64)
	if err1 != nil || err2 != nil {
		t.Fatalf("a pull's result starts with two numbers: %q", out)
	}
	return got, ms, parts[2]
}

// Why Auto does not read a stall from the core's counters (3.1.1) — held against the real core, so that nobody takes
// InboundTraffic for a measure of a line again. A core with a SOCKS inbound (what the tunnel feeds) and a "line"; one server
// that reads and never answers — a line the network has cut: it takes the connection and gives nothing back — and one that
// echoes. Three things are shown:
//   - the inbound's downlink grows on the line that answered nothing: it counts the inbound's own SOCKS replies;
//   - on Linux and Android the line's downlink does not grow while an answered connection is open: the core splices such a
//     connection and counts it when it ends;
//   - what the phone sent is counted as it passes, on the inbound and on the line.
//
// Until 3.1.0 "bytes up and none down" was read from the inbound's two counters; where they were on, every alarm was false.
// The app reads the tunnel's own payload counters instead (ci/hev-payload-stats.patch, TProxyService.payload).
func TestTheCoresCountersAreNoMeasureOfALine(t *testing.T) {
	listen := func() net.Listener {
		l, err := net.Listen("tcp", "127.0.0.1:0")
		if err != nil {
			t.Fatal(err)
		}
		return l
	}
	port := func(l net.Listener) int { return l.Addr().(*net.TCPAddr).Port }
	serve := func(l net.Listener, echo bool) {
		go func() {
			for {
				c, err := l.Accept()
				if err != nil {
					return
				}
				go func(c net.Conn) {
					defer c.Close()
					if echo {
						_, _ = io.Copy(c, c)
					} else {
						_, _ = io.Copy(io.Discard, c)
					}
				}(c)
			}
		}()
	}
	silent, echo := listen(), listen()
	defer silent.Close()
	defer echo.Close()
	serve(silent, false)
	serve(echo, true)
	socks := listen()
	socksPort := port(socks)
	socks.Close()

	config := fmt.Sprintf(`{
	  "log": {"loglevel": "warning"},
	  "stats": {},
	  "policy": {"system": {"statsInboundUplink": true, "statsInboundDownlink": true, "statsOutboundUplink": true, "statsOutboundDownlink": true}},
	  "inbounds": [{"tag": "socks", "protocol": "socks", "listen": "127.0.0.1", "port": %d, "settings": {"auth": "noauth"}}],
	  "outbounds": [{"tag": "line-a", "protocol": "freedom"}]
	}`, socksPort)
	cfg, err := coreserial.LoadJSONConfig(strings.NewReader(config))
	if err != nil {
		t.Fatal(err)
	}
	inst, err := core.New(cfg)
	if err != nil {
		t.Fatal(err)
	}
	if err := inst.Start(); err != nil {
		t.Fatal(err)
	}
	defer inst.Close()
	sm, ok := inst.GetFeature(corestats.ManagerType()).(corestats.Manager)
	if !ok || sm == nil {
		t.Fatal("the core has no stats manager")
	}
	inUp := func() int64 { return counterValue(sm, "inbound>>>socks>>>traffic>>>uplink") }
	inDown := func() int64 { return counterValue(sm, "inbound>>>socks>>>traffic>>>downlink") }
	lineUp := func() int64 { return counterValue(sm, "outbound>>>line-a>>>traffic>>>uplink") }
	lineDown := func() int64 { return counterValue(sm, "outbound>>>line-a>>>traffic>>>downlink") }
	// a SOCKS5 CONNECT by hand: the inbound answers it at once, before the outbound has dialled anything
	dial := func(to int) net.Conn {
		var c net.Conn
		var err error
		for i := 0; i < 40; i++ { // the inbound's listener comes up a moment after Start
			if c, err = net.DialTimeout("tcp", fmt.Sprintf("127.0.0.1:%d", socksPort), time.Second); err == nil {
				break
			}
			time.Sleep(50 * time.Millisecond)
		}
		if err != nil {
			t.Fatal(err)
		}
		_ = c.SetDeadline(time.Now().Add(5 * time.Second))
		if _, err := c.Write([]byte{5, 1, 0}); err != nil {
			t.Fatal(err)
		}
		greeting := make([]byte, 2)
		if _, err := io.ReadFull(c, greeting); err != nil || greeting[0] != 5 || greeting[1] != 0 {
			t.Fatalf("the SOCKS greeting: %v %v", greeting, err)
		}
		if _, err := c.Write([]byte{5, 1, 0, 1, 127, 0, 0, 1, byte(to >> 8), byte(to)}); err != nil {
			t.Fatal(err)
		}
		reply := make([]byte, 10)
		if _, err := io.ReadFull(c, reply); err != nil || reply[1] != 0 {
			t.Fatalf("the SOCKS reply: %v %v", reply, err)
		}
		return c
	}
	settle := func() { time.Sleep(400 * time.Millisecond) }
	payload := bytes.Repeat([]byte("x"), 3000)

	// a line that takes the bytes and gives none back
	up0, down0, lineUp0, lineDown0 := inUp(), inDown(), lineUp(), lineDown()
	c1 := dial(port(silent))
	defer c1.Close()
	if _, err := c1.Write(payload); err != nil {
		t.Fatal(err)
	}
	settle()
	if got := inUp() - up0; got < 3000 {
		t.Fatalf("what the phone sent is not in the inbound's uplink as it passes: %d", got)
	}
	if got := lineUp() - lineUp0; got < 3000 {
		t.Fatalf("what the line wrote to its server is not in its uplink as it passes: %d", got)
	}
	if got := lineDown() - lineDown0; got != 0 {
		t.Fatalf("a server that answered nothing gave the line %d bytes back", got)
	}
	if got := inDown() - down0; got <= 0 {
		t.Fatalf("the inbound's downlink was expected to grow by its own SOCKS replies on a line that answered nothing: %d", got)
	}

	// a line that answers: on Linux and Android its downlink says so only when the connection has ended
	lineDown1 := lineDown()
	c2 := dial(port(echo))
	if _, err := c2.Write(payload[:1000]); err != nil {
		t.Fatal(err)
	}
	if _, err := io.ReadFull(c2, make([]byte, 1000)); err != nil {
		t.Fatalf("the echo did not come back: %v", err)
	}
	settle()
	open := lineDown() - lineDown1
	c2.Close()
	var closed int64
	ended := time.Now()
	for time.Since(ended) < 15*time.Second { // the core ends the connection a few seconds after the phone's side has gone
		if closed = lineDown() - lineDown1; closed >= 1000 {
			break
		}
		time.Sleep(200 * time.Millisecond)
	}
	t.Logf("the line's downlink: %d bytes while the connection was open, %d bytes %.1f s after it was closed", open, closed, time.Since(ended).Seconds())
	if closed < 1000 {
		t.Fatalf("what the server answered is not in the line's downlink even after the connection ended: %d", closed)
	}
	if runtime.GOOS == "linux" || runtime.GOOS == "android" {
		if open != 0 {
			t.Fatalf("the core now counts a spliced connection as it passes (%d bytes while open): its counters may be a measure of a line after all — read the note above this test before changing what Auto reads", open)
		}
	} else if open < 1000 {
		t.Fatalf("without splice the answer was expected in the line's downlink while the connection was open: %d", open)
	}
}
