package handlers

import (
	"bytes"
	"io"
	"log"
	"net/http"
	"time"

	"github.com/gin-gonic/gin"
)

// DeviceHandler проксирует запросы к сервису устройств.
//
// Это шаг перехода (Strangler Fig): старые клиенты продолжают работать с
// монолитом, но новые эндпоинты уже обслуживает микросервис.
type DeviceHandler struct {
	BaseURL    string
	HTTPClient *http.Client
}

// NewDeviceHandler создаёт прокси к сервису устройств.
func NewDeviceHandler(baseURL string) *DeviceHandler {
	return &DeviceHandler{
		BaseURL: baseURL,
		HTTPClient: &http.Client{
			Timeout: 10 * time.Second,
		},
	}
}

// RegisterRoutes регистрирует маршруты устройств в API монолита.
func (h *DeviceHandler) RegisterRoutes(router *gin.RouterGroup) {
	devices := router.Group("/devices")
	{
		devices.GET("", h.GetDevices)
		devices.GET("/:id", h.GetDevice)
		devices.POST("/sync", h.SyncDevices)
		devices.POST("/:id/commands", h.CreateCommand)
	}
}

// GetDevices проксирует GET /api/v1/devices.
func (h *DeviceHandler) GetDevices(c *gin.Context) {
	h.proxy(c)
}

// GetDevice проксирует GET /api/v1/devices/:id.
func (h *DeviceHandler) GetDevice(c *gin.Context) {
	h.proxy(c)
}

// SyncDevices проксирует POST /api/v1/devices/sync.
func (h *DeviceHandler) SyncDevices(c *gin.Context) {
	h.proxy(c)
}

// CreateCommand проксирует POST /api/v1/devices/:id/commands.
func (h *DeviceHandler) CreateCommand(c *gin.Context) {
	h.proxy(c)
}

func (h *DeviceHandler) proxy(c *gin.Context) {
	if h.BaseURL == "" {
		c.JSON(http.StatusServiceUnavailable, gin.H{
			"error": "device-service is not configured",
			"code":  "DEVICE_SERVICE_UNAVAILABLE",
		})
		return
	}

	target := h.BaseURL + c.Request.URL.Path
	if rawQuery := c.Request.URL.RawQuery; rawQuery != "" {
		target += "?" + rawQuery
	}

	var body []byte
	if c.Request.Body != nil {
		body, _ = io.ReadAll(c.Request.Body)
	}

	request, err := http.NewRequestWithContext(
		c.Request.Context(),
		c.Request.Method,
		target,
		bytes.NewReader(body),
	)
	if err != nil {
		c.JSON(http.StatusBadGateway, gin.H{
			"error": "failed to build device-service request",
			"code":  "DEVICE_SERVICE_UNAVAILABLE",
		})
		return
	}

	for _, header := range []string{"Content-Type", "Idempotency-Key", "X-Request-Id"} {
		if value := c.GetHeader(header); value != "" {
			request.Header.Set(header, value)
		}
	}

	response, err := h.HTTPClient.Do(request)
	if err != nil {
		log.Printf("Failed to reach device-service: %v", err)
		c.JSON(http.StatusBadGateway, gin.H{
			"error": "device-service is unavailable",
			"code":  "DEVICE_SERVICE_UNAVAILABLE",
		})
		return
	}
	defer response.Body.Close()

	payload, err := io.ReadAll(response.Body)
	if err != nil {
		c.JSON(http.StatusBadGateway, gin.H{
			"error": "failed to read device-service response",
			"code":  "DEVICE_SERVICE_UNAVAILABLE",
		})
		return
	}

	contentType := response.Header.Get("Content-Type")
	if contentType == "" {
		contentType = "application/json; charset=utf-8"
	}
	c.Data(response.StatusCode, contentType, payload)
}
