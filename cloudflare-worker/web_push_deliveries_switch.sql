ALTER TABLE web_push_deliveries
RENAME TO web_push_deliveries_old;

ALTER TABLE web_push_deliveries_new
RENAME TO web_push_deliveries;