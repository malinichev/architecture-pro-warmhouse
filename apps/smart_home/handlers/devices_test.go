package handlers

import (
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/gin-gonic/gin"
)

func deviceRouter(baseURL string) *gin.Engine {
	gin.SetMode(gin.TestMode)
	router := gin.New()
	group := router.Group("/api/v1")
	NewDeviceHandler(baseURL).RegisterRoutes(group)
	return router
}

func TestDeviceHandlerProxiesList(t *testing.T) {
	upstream := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/api/v1/devices" {
			t.Errorf("unexpected upstream path: %s", r.URL.Path)
		}
		w.Header().Set("Content-Type", "application/json")
		_, _ = io.WriteString(w, `{"devices":[{"id":"1"}],"total":1}`)
	}))
	defer upstream.Close()

	router := deviceRouter(upstream.URL)
	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(http.MethodGet, "/api/v1/devices", nil)

	router.ServeHTTP(recorder, request)

	if recorder.Code != http.StatusOK {
		t.Fatalf("unexpected status: %d", recorder.Code)
	}
	if !strings.Contains(recorder.Body.String(), `"total":1`) {
		t.Errorf("unexpected body: %s", recorder.Body.String())
	}
}

func TestDeviceHandlerForwardsCommand(t *testing.T) {
	var method, path, body, idempotencyKey string
	upstream := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		method = r.Method
		path = r.URL.Path
		idempotencyKey = r.Header.Get("Idempotency-Key")
		payload, _ := io.ReadAll(r.Body)
		body = string(payload)
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusAccepted)
		_, _ = io.WriteString(w, `{"commandId":"c1","status":"COMPLETED"}`)
	}))
	defer upstream.Close()

	router := deviceRouter(upstream.URL)
	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(
		http.MethodPost,
		"/api/v1/devices/1/commands",
		strings.NewReader(`{"capability":"temperature","value":22}`),
	)
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Idempotency-Key", "key-1")

	router.ServeHTTP(recorder, request)

	if recorder.Code != http.StatusAccepted {
		t.Fatalf("unexpected status: %d", recorder.Code)
	}
	if method != http.MethodPost || path != "/api/v1/devices/1/commands" {
		t.Errorf("unexpected upstream call: %s %s", method, path)
	}
	if idempotencyKey != "key-1" {
		t.Errorf("idempotency key was not forwarded: %s", idempotencyKey)
	}
	if !strings.Contains(body, `"capability":"temperature"`) {
		t.Errorf("command body was not forwarded: %s", body)
	}
	if !strings.Contains(recorder.Body.String(), `"commandId":"c1"`) {
		t.Errorf("unexpected response body: %s", recorder.Body.String())
	}
}

func TestDeviceHandlerReturnsServiceUnavailableWithoutBaseURL(t *testing.T) {
	router := deviceRouter("")
	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(http.MethodGet, "/api/v1/devices", nil)

	router.ServeHTTP(recorder, request)

	if recorder.Code != http.StatusServiceUnavailable {
		t.Fatalf("unexpected status: %d", recorder.Code)
	}
	if !strings.Contains(recorder.Body.String(), "DEVICE_SERVICE_UNAVAILABLE") {
		t.Errorf("unexpected body: %s", recorder.Body.String())
	}
}

func TestDeviceHandlerReturnsBadGatewayWhenUpstreamIsDown(t *testing.T) {
	upstream := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {}))
	upstreamURL := upstream.URL
	upstream.Close()

	router := deviceRouter(upstreamURL)
	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(http.MethodGet, "/api/v1/devices", nil)

	router.ServeHTTP(recorder, request)

	if recorder.Code != http.StatusBadGateway {
		t.Fatalf("unexpected status: %d", recorder.Code)
	}
	if !strings.Contains(recorder.Body.String(), "DEVICE_SERVICE_UNAVAILABLE") {
		t.Errorf("unexpected body: %s", recorder.Body.String())
	}
}
