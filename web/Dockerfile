FROM node:24-alpine@sha256:deb5d6677935319519001805859a80efb24b45a7e9e291f574809f3b938eba6f AS base
ENV NEXT_TELEMETRY_DISABLED=1
WORKDIR /app/web

FROM base AS build
COPY web/package*.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY web/ ./
RUN --mount=type=cache,target=/app/web/.next/cache npm run build

FROM base
ENV NODE_ENV=production
COPY --from=build /app/web/node_modules ./node_modules
COPY --from=build --chown=node:node /app/web/package.json ./
COPY --from=build --chown=node:node /app/web/.next ./.next
COPY --chown=node:node src/main/resources/static /app/src/main/resources/static
USER node
EXPOSE 3000
HEALTHCHECK --interval=15s --timeout=4s --start-period=10s --retries=4 CMD wget -q -O /dev/null http://127.0.0.1:3000/health/live || exit 1
CMD ["node","node_modules/next/dist/bin/next","start"]
