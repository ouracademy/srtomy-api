-- The count of calls per IP to the public endpoints that write (ouracademy/srtomy-api#220), kept in
-- Postgres so it holds with any number of instances. One row per IP: the minute it started and the
-- calls made in it.
CREATE TABLE public_rate_limit (
    ip character varying(100) PRIMARY KEY,
    window_start timestamp with time zone NOT NULL,
    requests integer NOT NULL
);
