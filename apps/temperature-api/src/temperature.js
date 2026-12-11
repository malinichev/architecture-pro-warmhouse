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
const TEMPERATURE_STEP = 0.01;
const TEMPERATURE_DECIMALS = 2;

/**
 * Rounds a value to the resolution of the reported temperature (0.01 °C).
 *
 * @param {number} value
 * @returns {number}
 */
function roundTemperature(value) {
  const factor = 10 ** TEMPERATURE_DECIMALS;
  return Math.round(value * factor) / factor;
}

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
 * Produces a random temperature inside the 18..24 range, rounded to 0.01.
 *
 * @param {() => number} random
 * @returns {number}
 */
function randomTemperature(random = Math.random) {
  return roundTemperature(MIN_TEMPERATURE + random() * (MAX_TEMPERATURE - MIN_TEMPERATURE));
}

/**
 * Makes sure a reading never repeats the previous one: if the generated value
 * equals it, the value is shifted by one step (wrapping at the range border).
 *
 * @param {number|undefined} previousValue
 * @param {number} value
 * @returns {number}
 */
function differentFrom(previousValue, value) {
  if (previousValue === undefined || value !== previousValue) {
    return value;
  }

  const shifted = value + TEMPERATURE_STEP <= MAX_TEMPERATURE
    ? value + TEMPERATURE_STEP
    : value - TEMPERATURE_STEP;

  return roundTemperature(shifted);
}

/**
 * Builds the payload consumed by the smart_home monolith.
 *
 * @param {{location?: string, sensorId?: string}} ids
 * @param {{now?: () => Date, random?: () => number, previousValue?: number}} [deps]
 * @returns {object}
 */
function buildTemperatureResponse(
  ids,
  { now = () => new Date(), random = Math.random, previousValue } = {},
) {
  const { location, sensorId } = resolveIds(ids);
  const value = differentFrom(previousValue, randomTemperature(random));

  return {
    value,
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
