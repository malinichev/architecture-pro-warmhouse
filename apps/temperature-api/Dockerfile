FROM node:20.20.2-alpine

WORKDIR /app

COPY --chown=node:node package.json ./
COPY --chown=node:node server.js ./
COPY --chown=node:node src ./src

# Host files may be 0600; make sure the unprivileged runtime user can read them.
RUN chmod -R a+rX /app

ENV NODE_ENV=production \
    PORT=8081

EXPOSE 8081

USER node

CMD ["node", "server.js"]
