# AWS setup and deployment

These steps have not been run yet; they are the exact commands to run on your own AWS account
(free tier covers most of this; Bedrock model calls are billed per token and cost a few rupees for testing).

## 1. Turn on Amazon Bedrock for the assistant

1. AWS Console → Amazon Bedrock → Model access → request access to **Anthropic Claude 3 Haiku** in region `ap-south-1` (Mumbai) or `us-east-1`.
2. Create an IAM user or role with the `bedrock:InvokeModel` permission and configure credentials locally:

```bash
aws configure            # access key, secret, region ap-south-1
```

3. Run payment-service with Bedrock enabled:

```bash
export BEDROCK_ENABLED=true
export AWS_REGION=ap-south-1
export BEDROCK_MODEL_ID=anthropic.claude-3-haiku-20240307-v1:0
mvn -pl payment-service spring-boot:run
```

4. Ask a question; the response `mode` should read `bedrock:anthropic.claude-3-haiku...` instead of `extractive`:

```bash
curl -s -X POST localhost:8080/api/v1/assistant/ask -H "Content-Type: application/json" \
  -d '{"question":"Can I refund a payment I never captured?"}'
```

## 2. Database on Amazon RDS

Create a PostgreSQL 16 instance (db.t3.micro, free tier), create databases `payments` and `ledger`,
then set `DB_URL`, `DB_USER` and `DB_PASSWORD` for each service.

## 3. Deploy both services (Amazon ECR + AWS App Runner)

```bash
mvn -B package -DskipTests
aws ecr create-repository --repository-name payflow-payment
aws ecr create-repository --repository-name payflow-ledger
aws ecr get-login-password | docker login --username AWS --password-stdin <account-id>.dkr.ecr.<region>.amazonaws.com

docker build -t payflow-ledger ledger-service
docker tag payflow-ledger <account-id>.dkr.ecr.<region>.amazonaws.com/payflow-ledger:latest
docker push <account-id>.dkr.ecr.<region>.amazonaws.com/payflow-ledger:latest
# repeat for payment-service
```

In App Runner, create one service per image (port 8081 for ledger, 8080 for payment), set the
environment variables above, and set `LEDGER_URL` on payment-service to the ledger service's App Runner URL.
Give the payment-service instance role the `bedrock:InvokeModel` permission.

## After you run these

Once Bedrock answers through the API and the services are live on AWS, "Amazon Bedrock" and
"AWS (App Runner, ECR, RDS)" can move from "(Familiar)" to real, project-backed skills on the resume.
