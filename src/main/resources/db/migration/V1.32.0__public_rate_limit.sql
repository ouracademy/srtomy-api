-- The buckets of Bucket4j for the rate per IP of the public endpoints that write
-- (ouracademy/srtomy-api#220), shared by every instance. The columns are the ones Bucket4j expects.
CREATE TABLE public_rate_limit (
    id text PRIMARY KEY,
    state bytea,
    -- Milliseconds since the epoch after which the bucket is full again and the row can go.
    expires_at bigint
);
