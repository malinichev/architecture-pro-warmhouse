'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { createServer } = require('../src/app');

async function withServer(run) {
  const server = createServer();
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  try {
    await run(`http://127.0.0.1:${port}`);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
}

test('GET /health reports ok', async () => {
  await withServer(async (baseUrl) => {
    const response = await fetch(`${baseUrl}/health`);
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { status: 'ok' });
  });
});

test('GET /temperature?location=Bedroom returns a temperature payload for that room', async () => {
  await withServer(async (baseUrl) => {
    const response = await fetch(`${baseUrl}/temperature?location=Bedroom`);
    assert.equal(response.status, 200);
    assert.equal(response.headers.get('content-type'), 'application/json; charset=utf-8');

    const body = await response.json();
    assert.equal(body.location, 'Bedroom');
    assert.equal(body.sensor_id, '2');
    assert.equal(body.sensor_type, 'temperature');
    assert.equal(body.unit, '°C');
    assert.equal(body.status, 'active');
    assert.equal(typeof body.value, 'number');
    assert.ok(body.value >= 18 && body.value <= 24);
    assert.ok(!Number.isNaN(Date.parse(body.timestamp)));
    assert.equal(body.description, 'Random temperature for Bedroom');
  });
});

test('GET /temperature/:sensorId returns a temperature payload for that sensor', async () => {
  await withServer(async (baseUrl) => {
    const response = await fetch(`${baseUrl}/temperature/3`);
    assert.equal(response.status, 200);

    const body = await response.json();
    assert.equal(body.location, 'Kitchen');
    assert.equal(body.sensor_id, '3');
  });
});

test('GET /temperature without parameters falls back to the unknown location', async () => {
  await withServer(async (baseUrl) => {
    const response = await fetch(`${baseUrl}/temperature`);
    assert.equal(response.status, 200);

    const body = await response.json();
    assert.equal(body.location, 'Unknown');
    assert.equal(body.sensor_id, '0');
  });
});

test('GET /temperature returns a different value on every consecutive call', async () => {
  await withServer(async (baseUrl) => {
    let previous;
    for (let i = 0; i < 5; i += 1) {
      const response = await fetch(`${baseUrl}/temperature?location=Kitchen`);
      const body = await response.json();
      if (previous !== undefined) {
        assert.notEqual(body.value, previous, 'expected consecutive calls to differ');
      }
      previous = body.value;
    }
  });
});

test('GET /temperature keeps a separate last value per sensor', async () => {
  await withServer(async (baseUrl) => {
    for (const sensorId of ['1', '2']) {
      const first = await (await fetch(`${baseUrl}/temperature/${sensorId}`)).json();
      const second = await (await fetch(`${baseUrl}/temperature/${sensorId}`)).json();
      assert.notEqual(second.value, first.value, `expected sensor ${sensorId} values to differ`);
    }
  });
});

test('unknown routes return a JSON 404', async () => {
  await withServer(async (baseUrl) => {
    const response = await fetch(`${baseUrl}/nope`);
    assert.equal(response.status, 404);
    assert.deepEqual(await response.json(), { error: 'Not found' });
  });
});

test('only GET is allowed on /temperature', async () => {
  await withServer(async (baseUrl) => {
    const response = await fetch(`${baseUrl}/temperature?location=Kitchen`, { method: 'POST' });
    assert.equal(response.status, 405);
    assert.deepEqual(await response.json(), { error: 'Method not allowed' });
  });
});
