'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { resolveIds, randomTemperature, buildTemperatureResponse } = require('../src/temperature');

test('resolveIds derives sensor id from a known location', () => {
  assert.deepEqual(resolveIds({ location: 'Living Room' }), {
    location: 'Living Room',
    sensorId: '1',
  });
  assert.deepEqual(resolveIds({ location: 'Bedroom' }), {
    location: 'Bedroom',
    sensorId: '2',
  });
  assert.deepEqual(resolveIds({ location: 'Kitchen' }), {
    location: 'Kitchen',
    sensorId: '3',
  });
});

test('resolveIds falls back to sensor id 0 for an unknown location', () => {
  assert.deepEqual(resolveIds({ location: 'Garage' }), {
    location: 'Garage',
    sensorId: '0',
  });
});

test('resolveIds derives location from a known sensor id', () => {
  assert.deepEqual(resolveIds({ sensorId: '1' }), {
    location: 'Living Room',
    sensorId: '1',
  });
  assert.deepEqual(resolveIds({ sensorId: '2' }), {
    location: 'Bedroom',
    sensorId: '2',
  });
  assert.deepEqual(resolveIds({ sensorId: '3' }), {
    location: 'Kitchen',
    sensorId: '3',
  });
});

test('resolveIds uses Unknown location for an unknown sensor id', () => {
  assert.deepEqual(resolveIds({ sensorId: '99' }), {
    location: 'Unknown',
    sensorId: '99',
  });
});

test('resolveIds keeps both values when location and sensor id are provided', () => {
  assert.deepEqual(resolveIds({ location: 'Attic', sensorId: '42' }), {
    location: 'Attic',
    sensorId: '42',
  });
});

test('resolveIds defaults to Unknown location and sensor id 0 when nothing is provided', () => {
  assert.deepEqual(resolveIds({}), {
    location: 'Unknown',
    sensorId: '0',
  });
});

test('randomTemperature stays within the 18..24 range and is rounded to one decimal', () => {
  assert.equal(randomTemperature(() => 0), 18);
  assert.equal(randomTemperature(() => 1), 24);
  assert.equal(randomTemperature(() => 0.123456), 18.7);
});

test('buildTemperatureResponse returns the contract expected by the monolith', () => {
  const timestamp = new Date('2026-01-02T03:04:05.000Z');
  const response = buildTemperatureResponse(
    { location: 'Bedroom', sensorId: '2' },
    { now: () => timestamp, random: () => 0.5 },
  );

  assert.deepEqual(response, {
    value: 21,
    unit: '°C',
    timestamp: '2026-01-02T03:04:05.000Z',
    location: 'Bedroom',
    status: 'active',
    sensor_id: '2',
    sensor_type: 'temperature',
    description: 'Random temperature for Bedroom',
  });
});

test('buildTemperatureResponse resolves missing ids before building the payload', () => {
  const response = buildTemperatureResponse(
    { sensorId: '3' },
    { now: () => new Date('2026-01-02T03:04:05.000Z'), random: () => 0 },
  );

  assert.equal(response.location, 'Kitchen');
  assert.equal(response.sensor_id, '3');
  assert.equal(response.value, 18);
});
