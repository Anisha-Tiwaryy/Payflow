# Transaction limits and declines (sample merchant policy for PayFlow)

A single payment cannot exceed 200,000 INR. Larger purchases must be split into separate payments or paid by bank transfer.

Each customer can spend at most 500,000 INR per day across all merchants, and can make at most 10 payments per day. Payments above these limits are declined with a reason code.

Supported currencies are INR and USD. Payments in any other currency are declined with the reason code CURRENCY_NOT_SUPPORTED.

A declined payment is never charged. The customer can retry after the daily limit resets at midnight UTC.
