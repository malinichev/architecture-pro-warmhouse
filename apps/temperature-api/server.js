'use strict';

const { createServer } = require('./src/app');

const port = Number(process.env.PORT || 8081);
const host = process.env.HOST || '0.0.0.0';

const server = createServer();

server.listen(port, host, () => {
  console.log(`temperature-api listening on http://${host}:${port}`);
});

function shutdown(signal) {
  console.log(`${signal} received, shutting down temperature-api`);
  server.close(() => process.exit(0));
}

process.on('SIGINT', () => shutdown('SIGINT'));
process.on('SIGTERM', () => shutdown('SIGTERM'));
