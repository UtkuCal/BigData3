# POS Simulator

Standalone point-of-sale generator. It knows nothing about the rest of the
system: it only writes expense records to Kafka.

Each record has the format:

    user_id,date_time,description,type,count,payment

and is sent to the topic of the employee's department
(`accounting`, `research`, `sales`, `operations`).
The employee -> department list is read from `employees.json`.

## Run

    python3 -m venv venv
    venv/bin/pip install -r requirements.txt
    venv/bin/python pos_simulator.py

The Kafka address can be changed with `KAFKA_BOOTSTRAP` (default `localhost:9092`).
