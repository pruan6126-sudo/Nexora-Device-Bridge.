import "dotenv/config";
import cors from "cors";
import express from "express";
import helmet from "helmet";

const app = express();
const port = Number(process.env.PORT ?? 3000);

app.use(helmet());
app.use(cors());
app.use(express.json({ limit: "32kb" }));

app.get("/health", (_request, response) => {
  response.json({
    service: "Nexora Device Bridge API",
    status: "ok",
    version: "0.1.0",
  });
});

app.listen(port, () => {
  console.log(`Nexora API listening on port ${port}`);
});
