package services

import (
	"encoding/json"
	"fmt"
	"net/http"
	"time"
)

// TelemetryService получает свежие показания из сервиса телеметрии.
//
// Монолит использует его вместо прямого вызова temperature-api, когда
// задана переменная TELEMETRY_SERVICE_URL: так чтение температуры
// постепенно переезжает из монолита в микросервис.
type TelemetryService struct {
	BaseURL    string
	HTTPClient *http.Client
}

// telemetryReadingResponse описывает ответ telemetry-service.
type telemetryReadingResponse struct {
	DeviceID   string    `json:"deviceId"`
	Metric     string    `json:"metric"`
	Value      float64   `json:"value"`
	Unit       string    `json:"unit"`
	RecordedAt time.Time `json:"recordedAt"`
	Location   string    `json:"location"`
}

// NewTelemetryService создаёт клиент сервиса телеметрии.
func NewTelemetryService(baseURL string) *TelemetryService {
	return &TelemetryService{
		BaseURL: baseURL,
		HTTPClient: &http.Client{
			Timeout: 5 * time.Second,
		},
	}
}

// GetLatestByID возвращает последнее показание устройства.
func (s *TelemetryService) GetLatestByID(deviceID string) (*TemperatureResponse, error) {
	url := fmt.Sprintf("%s/api/v1/telemetry/%s/latest", s.BaseURL, deviceID)

	resp, err := s.HTTPClient.Get(url)
	if err != nil {
		return nil, fmt.Errorf("error fetching telemetry: %w", err)
	}
	defer resp.Body.Close()

	if resp.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("unexpected status code: %d", resp.StatusCode)
	}

	var payload telemetryReadingResponse
	if err := json.NewDecoder(resp.Body).Decode(&payload); err != nil {
		return nil, fmt.Errorf("error decoding telemetry response: %w", err)
	}

	return &TemperatureResponse{
		Value:      payload.Value,
		Unit:       payload.Unit,
		Timestamp:  payload.RecordedAt,
		Location:   payload.Location,
		Status:     "active",
		SensorID:   payload.DeviceID,
		SensorType: payload.Metric,
	}, nil
}
