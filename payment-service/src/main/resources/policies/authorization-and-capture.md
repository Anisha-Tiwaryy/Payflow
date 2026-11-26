# Authorization and capture (sample merchant policy for PayFlow)

An authorization places a hold on the customer's funds without moving money. The merchant must capture the payment to actually collect the funds.

Authorizations expire after 7 days if they are not captured. Expired authorizations release the hold automatically and cannot be captured.

A capture can be for the full authorized amount or a smaller amount. Capturing more than the authorized amount is not allowed; create a new payment instead.

Every create-payment request must carry an Idempotency-Key header. Retrying with the same key and the same request returns the original payment instead of charging the customer twice.
