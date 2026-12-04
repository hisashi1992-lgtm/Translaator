# Optional OpenAI translation gateway

Requires a separately billed OpenAI API project. ChatGPT Plus is not API credit. Create a project API key in the OpenAI Platform, keep it server-side, and set OPENAI_API_KEY and a randomly generated GATEWAY_TOKEN (at least 32 characters) in the hosting environment. Never put the OpenAI key in the APK or Git.

Run python3 gateway/server.py on a server behind an HTTPS reverse proxy forwarding /translate to localhost:8080. Do not expose the plain HTTP listener. Set a proxy request timeout and size limit. Configure the app with the HTTPS /translate URL and gateway access token (not the OpenAI key). Leaving the URL blank disables GPT.

Uses gpt-6-luna, reasoning none, structured outputs, one request per screen, and store=false. The default rolling limit of 200 requests per 24 hours is in memory for one running process; it resets on restart, is not a guaranteed monetary cap, and is not shared across replicas. Set DAILY_REQUEST_LIMIT as needed. Monitor API usage and configure billing limits/alerts on the platform. No hosting or API account is provisioned by this repository. End-to-end testing requires valid credentials and a deployed gateway.
