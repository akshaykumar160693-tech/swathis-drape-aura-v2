-- The operational RPC wrappers call implementation functions in the private schema.
-- Keep this usage grant for authenticated callers; table access remains restricted.
grant usage on schema private to authenticated;
