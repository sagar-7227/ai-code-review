# 🚀 AI Code Review Assistant
_Automated PR Review System powered by Java, Spring Boot, GitHub Webhooks, and OpenAI LLM._

This service automatically performs **code reviews** on GitHub pull requests and posts AI-generated inline comments directly inside the PR.

---

## ✨ Features

- 🔗 GitHub Webhook integration
- 🤖 AI-powered semantic code review (OpenAI GPT models)
- 📄 Multi-file diff analysis
- 🧩 Intelligent diff splitting per file
- 💬 Inline GitHub PR comments
- 📡 Async processing to avoid webhook timeouts
- 💾 Persistent review history via PostgreSQL
- ⏱️ Automatic retry on rate limits

---

# 🏗️ Architecture Overview

### High-Level Flow

Developer opens PR

│
GitHub Webhook → 

Webhook Controller → Async Review Service
│

├── GitHubClient (fetch diff)

├── DiffSplitter (chunk diffs)

├── OpenAiLlmClient (AI review)

├── Database (store review)

└── GitHub Review API (post comments)

---

# ⚙️ System Components

## 1️⃣ Webhook Controller
Handles GitHub webhook events.

- Accepts payload
- Parses into DTO
- Immediately responds with **200 OK**
- Calls asynchronous review service

GitHub requires webhook responses **within 10 seconds**, so async processing is mandatory.

---

## 2️⃣ PullRequestReviewService (Async)

Core workflow:

1. Fetch PR diff
2. Clean and split diff using `DiffSplitter`
3. Build LLM request
4. Send each file chunk to OpenAI
5. Aggregate & store results
6. Post review comments to GitHub

This is the "engine" of the review system.

---

## 3️⃣ DiffSplitter Utility

Splits full PR diffs such as:

diff --git a/A.java b/A.java

diff --git a/B.java b/B.java

into independent per-file chunks.

Prevents LLM overload and speeds up processing.

---

## 4️⃣ OpenAiLlmClient

- Calls OpenAI `/v1/chat/completions`
- Retries on rate limit (429)
- Truncates oversized diffs
- Ensures JSON response format
- Converts AI output → `ReviewComment` objects

---

## 5️⃣ GitHubClient

### Responsibilities:

- Fetch PR diff with:

Accept: application/vnd.github.v3.diff

- Submit review comments with:

POST /repos/{repo}/pulls/{pr}/reviews

---

## 6️⃣ Database Schema (PostgreSQL)

### Pull Request Table

id | provider_pr_id | repository_full_name | branch | author | status | created_at

### Review Table

id | pull_request_id | model | summary | created_at

### Review Comments Table

id | review_id | file_path | line_number | severity | category | comment_text

---

# 🔧 Configuration

Create your `application.yml`:

```yaml
server:
  port: 8080

spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/ai_review
    username: postgres
    password: password
  jpa:
    hibernate:
      ddl-auto: update

github:
  app:
    token: ghp_xxx_your_github_token

openai:
  base-url: https://api.openai.com
  api-key: sk-xxx
  model: gpt-4o-mini
  
```

---

---

## Code Analysis

````
🧵 Async Setup

Enable async:

@EnableAsync
@SpringBootApplication
public class AiReviewApplication {}

---

Webhook returns immediately:

@PostMapping
public ResponseEntity<String> handleWebhook(@RequestBody String payload) {
    reviewService.handlePullRequestEvent(event); // async
    return ResponseEntity.ok("Accepted");
}

---

🤖 OpenAI Review Request
Example payload sent to OpenAI:

{
  "model": "gpt-4o-mini",
  "response_format": { "type": "json_object" },
  "messages": [
    { "role": "system", "content": "You are a senior Java reviewer. Return JSON only." },
    { "role": "user", "content": "File: App.java\nDiff: @@ -1,2 +1,2 @@" }
  ]
}

---
Expected LLM Output:

{
  "comments": [
    {
      "filePath": "src/main/java/App.java",
      "lineNumber": 12,
      "severity": "MEDIUM",
      "category": "CODE_SMELL",
      "commentText": "Avoid unnecessary object creation."
    }
  ]
}

---

📤 Posting Comments to GitHub
GitHubClient.postReviewComments submits:

{
  "body": "AI generated 4 review comments.",
  "event": "COMMENT",
  "comments": [
    {
      "path": "App.java",
      "position": 12,
      "body": "Improve null handling."
    }
  ]
}


GitHub automatically creates a full PR review.

````

## 🧪 Testing

Send a sample webhook:

````

curl --location 'http://localhost:8080/webhook/github' \
--header 'Content-Type: application/json' \
--data '@sample_webhook.json'

````

## ✨ Project Lookouts

![pull_requests.png](pull_requests.png)

![reviews.png](reviews.png)

![reviews-comment.png](reviews-comment.png)

-----