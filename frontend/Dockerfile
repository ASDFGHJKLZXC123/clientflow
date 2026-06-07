# Development image for the ClientFlow frontend (Vite dev server).
FROM node:20.19-alpine

WORKDIR /app

# Copy package.json and the committed package-lock.json.
COPY package*.json ./

# Install from the lockfile for reproducible, deterministic builds.
RUN npm ci

# Copy the rest of the application sources.
COPY . .

EXPOSE 5173

CMD ["npm", "run", "dev", "--", "--host", "0.0.0.0"]
