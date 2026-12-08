'use strict';

const http = require('node:http');

const { buildTemperatureResponse } = require('./temperature');

const JSON_HEADERS = { 'Content-Type': 'application/json; charset=utf-8' };

function sendJson(response, statusCode, payload) {
  response.writeHead(statusCode, JSON_HEADERS);
  response.end(JSON.stringify(payload));
}

function temperatureFromQuery(searchParams) {
  return buildTemperatureResponse({
    location: searchParams.get('location') || '',
    sensorId: searchParams.get('sensorId') || searchParams.get('sensor_id') || '',
  });
}

function handleRequest(request, response) {
  const url = new URL(request.url, 'http://localhost');
  const path = url.pathname;

  const isHealth = path === '/health';
  const isTemperature = path === '/temperature' || /^\/temperature\/[^/]+$/.test(path);

  if (isHealth || isTemperature) {
    if (request.method !== 'GET') {
      sendJson(response, 405, { error: 'Method not allowed' });
      return;
    }

    if (isHealth) {
      sendJson(response, 200, { status: 'ok' });
      return;
    }

    if (path === '/temperature') {
      sendJson(response, 200, temperatureFromQuery(url.searchParams));
      return;
    }

    const sensorId = decodeURIComponent(path.slice('/temperature/'.length));
    sendJson(response, 200, buildTemperatureResponse({ sensorId }));
    return;
  }

  sendJson(response, 404, { error: 'Not found' });
}

/**
 * Creates the temperature API HTTP server (does not listen).
 *
 * @returns {import('node:http').Server}
 */
function createServer() {
  return http.createServer(handleRequest);
}

module.exports = {
  createServer,
  handleRequest,
};
