package services

import (
	"io"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"
)

func TestTelemetryServiceGetLatestByID(t *testing.T) {
	var gotPath string
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		gotPath = r.URL.Path
		w.Header().Set("Content-Type", "application/json")
		_, _ = io.WriteString(w, `{
			"deviceId": "7",
			"metric": "temperature",
			"value": 21.4,
			"unit": "°C",
			"location": "Bedroom",
			"recordedAt": "2026-01-15T09:34:58Z",
			"source": "temperature-api"
		}`)
	}))
	defer server.Close()

	service := NewTelemetryService(server.URL)

	reading, err := service.GetLatestByID("7")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if gotPath != "/api/v1/telemetry/7/latest" {
		t.Errorf("unexpected path: %s", gotPath)
	}
	if reading.Value != 21.4 {
		t.Errorf("unexpected value: %v", reading.Value)
	}
	if reading.Unit != "°C" {
		t.Errorf("unexpected unit: %s", reading.Unit)
	}
	if reading.Location != "Bedroom" {
		t.Errorf("unexpected location: %s", reading.Location)
	}
	if reading.Status != "active" {
		t.Errorf("unexpected status: %s", reading.Status)
	}

	expected := time.Date(2026, 1, 15, 9, 34, 58, 0, time.UTC)
	if !reading.Timestamp.Equal(expected) {
		t.Errorf("unexpected timestamp: %s", reading.Timestamp)
	}
}

func TestTelemetryServiceReturnsErrorForUnknownDevice(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusNotFound)
		_, _ = io.WriteString(w, `{"code":"NOT_FOUND"}`)
	}))
	defer server.Close()

	service := NewTelemetryService(server.URL)

	if _, err := service.GetLatestByID("999"); err == nil {
		t.Fatal("expected an error for an unknown device")
	}
}

func TestTelemetryServiceReturnsErrorForBrokenJSON(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `{not json`)
	}))
	defer server.Close()

	service := NewTelemetryService(server.URL)

	if _, err := service.GetLatestByID("1"); err == nil {
		t.Fatal("expected an error for a broken response")
	}
}
