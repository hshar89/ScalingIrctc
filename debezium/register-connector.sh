#!/bin/bash
# Register the Debezium Postgres connector for the outbox table
# Run this after docker-compose is up and kafka-connect is ready

echo "Waiting for Kafka Connect to be ready..."
until curl -s http://localhost:8083/connectors > /dev/null 2>&1; do
    sleep 2
done
echo "Kafka Connect is ready."

curl -X POST http://localhost:8083/connectors \
  -H "Content-Type: application/json" \
  -d '{
    "name": "irctc-outbox-connector",
    "config": {
        "connector.class": "io.debezium.connector.postgresql.PostgresConnector",
        "database.hostname": "postgres",
        "database.port": "5432",
        "database.user": "postgres",
        "database.password": "postgres",
        "database.dbname": "irctc",
        "topic.prefix": "irctc",
        "table.include.list": "public.booking_event_outbox",
        "transforms": "outbox",
        "transforms.outbox.type": "io.debezium.transforms.outbox.EventRouter",
        "transforms.outbox.table.field.event.id": "id",
        "transforms.outbox.table.field.event.key": "aggregate_id",
        "transforms.outbox.table.field.event.type": "event_type",
        "transforms.outbox.table.field.event.payload": "payload",
        "transforms.outbox.table.fields.additional.placement": "event_type:header",
        "transforms.outbox.route.by.field": "aggregate_type",
        "transforms.outbox.route.topic.replacement": "irctc.events.${routedByValue}",
        "transforms.outbox.table.expand.json.payload": true,
        "plugin.name": "pgoutput",
        "slot.name": "irctc_outbox_slot",
        "publication.name": "irctc_outbox_publication"
    }
}'

echo ""
echo "Connector registered. Check status:"
curl -s http://localhost:8083/connectors/irctc-outbox-connector/status | python3 -m json.tool
