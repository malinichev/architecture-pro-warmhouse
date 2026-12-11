package handlers

import (
	"io"
	"net/http"
	"net/http/httptest"
	"testing"

	"smarthome/services"
)

func temperatureServer(value string) *httptest.Server {
	return httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		_, _ = io.WriteString(w, `{
			"deviceId": "1",
			"value": `+value+`,
			"unit": "°C",
			"location": "Living Room",
			"recordedAt": "2026-01-15T09:34:58Z"
		}`)
	}))
}

func TestReadTemperaturePrefersTelemetryService(t *testing.T) {
	telemetry := temperatureServer("22.5")
	defer telemetry.Close()
	fallback := temperatureServer("11.1")
	defer fallback.Close()

	handler := NewSensorHandler(
		nil,
		services.NewTemperatureService(fallback.URL),
		services.NewTelemetryService(telemetry.URL),
	)

	reading, err := handler.readTemperature("1")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if reading.Value != 22.5 {
		t.Errorf("expected the telemetry value, got %v", reading.Value)
	}
}

func TestReadTemperatureFallsBackToTemperatureAPI(t *testing.T) {
	telemetry := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusInternalServerError)
	}))
	defer telemetry.Close()
	fallback := temperatureServer("11.1")
	defer fallback.Close()

	handler := NewSensorHandler(
		nil,
		services.NewTemperatureService(fallback.URL),
		services.NewTelemetryService(telemetry.URL),
	)

	reading, err := handler.readTemperature("1")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if reading.Value != 11.1 {
		t.Errorf("expected the fallback value, got %v", reading.Value)
	}
}

func TestReadTemperatureUsesTemperatureAPIWithoutTelemetryService(t *testing.T) {
	fallback := temperatureServer("11.1")
	defer fallback.Close()

	handler := NewSensorHandler(nil, services.NewTemperatureService(fallback.URL), nil)

	reading, err := handler.readTemperature("1")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if reading.Value != 11.1 {
		t.Errorf("expected the temperature-api value, got %v", reading.Value)
	}
}
