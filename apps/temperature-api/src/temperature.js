'use strict';

const LOCATION_BY_SENSOR_ID = {
  1: 'Living Room',
  2: 'Bedroom',
  3: 'Kitchen',
};

const SENSOR_ID_BY_LOCATION = {
  'Living Room': '1',
  Bedroom: '2',
  Kitchen: '3',
};

const MIN_TEMPERATURE = 18;
const MAX_TEMPERATURE = 24;

/**
 * Resolves the location and sensor id pair, filling the missing value from the
 * known room mapping (the same mapping the monolith was designed around).
 *
 * @param {{location?: string, sensorId?: string}} ids
 * @returns {{location: string, sensorId: string}}
 */
function resolveIds({ location, sensorId } = {}) {
  let resolvedLocation = location || '';
  let resolvedSensorId = sensorId || '';

  if (!resolvedLocation) {
    resolvedLocation = LOCATION_BY_SENSOR_ID[resolvedSensorId] || 'Unknown';
  }

  if (!resolvedSensorId) {
    resolvedSensorId = SENSOR_ID_BY_LOCATION[resolvedLocation] || '0';
  }

  return { location: resolvedLocation, sensorId: resolvedSensorId };
}

/**
 * Produces a random temperature inside the 18..24 range, rounded to 0.1.
 *
 * @param {() => number} random
 * @returns {number}
 */
function randomTemperature(random = Math.random) {
  const value = MIN_TEMPERATURE + random() * (MAX_TEMPERATURE - MIN_TEMPERATURE);
  return Math.round(value * 10) / 10;
}

/**
 * Builds the payload consumed by the smart_home monolith.
 *
 * @param {{location?: string, sensorId?: string}} ids
 * @param {{now?: () => Date, random?: () => number}} [deps]
 * @returns {object}
 */
function buildTemperatureResponse(ids, { now = () => new Date(), random = Math.random } = {}) {
  const { location, sensorId } = resolveIds(ids);

  return {
    value: randomTemperature(random),
    unit: '°C',
    timestamp: now().toISOString(),
    location,
    status: 'active',
    sensor_id: sensorId,
    sensor_type: 'temperature',
    description: `Random temperature for ${location}`,
  };
}

module.exports = {
  resolveIds,
  randomTemperature,
  buildTemperatureResponse,
};
