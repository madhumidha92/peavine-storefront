FROM node:24-alpine
WORKDIR /app
COPY package.json ./
RUN npm install
COPY app app
COPY render.mjs ./
RUN npm run build
USER node
CMD ["npm","start"]
