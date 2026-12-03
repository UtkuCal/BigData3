import json
import os
import random
import time
from datetime import datetime

from confluent_kafka import Producer

BOOTSTRAP = os.environ.get("KAFKA_BOOTSTRAP", "localhost:9092")
producer = Producer({"bootstrap.servers": BOOTSTRAP})

# dept.csv: deptno -> Kafka topic
DEPT_TOPIC = {10: "accounting", 20: "research", 30: "sales", 40: "operations"}

# employees.json: empno -> deptno (kasanin tanidigi personel listesi)
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "employees.json")) as f:
    EMPLOYEES = {int(k): v for k, v in json.load(f).items()}

# type -> [(description, min unit price, max unit price, max count)]
ITEMS = {
    "food": [("macaroni", 1, 4, 10), ("bread", 1, 3, 5), ("coffee", 3, 8, 4), ("cheese", 5, 20, 3)],
    "appliances": [("fridge", 400, 1500, 1), ("toaster", 20, 80, 1), ("microwave", 80, 300, 1)],
    "entertainment": [("cinema", 8, 20, 4), ("concert", 40, 150, 2), ("book", 10, 40, 3)],
    "clothing": [("t-shirt", 10, 40, 3), ("shoes", 50, 200, 1), ("jacket", 60, 250, 1)],
}


def generate_expense():
    user_id = random.choice(list(EMPLOYEES))
    exp_type = random.choice(list(ITEMS))
    description, lo, hi, max_count = random.choice(ITEMS[exp_type])
    count = random.randint(1, max_count)
    payment = round(count * random.uniform(lo, hi), 2)
    date_time = datetime.now().strftime("%Y-%m-%d %H:%M:%S")

    record = f"{user_id},{date_time},{description},{exp_type},{count},{payment:.2f}"
    topic = DEPT_TOPIC[EMPLOYEES[user_id]]
    return topic, str(user_id), record


def on_delivery(err, msg):
    if err is not None:
        print(f"!! Gonderilemedi: {err}", flush=True)


def main():
    print("POS Simulator started. Ctrl+C to stop.\n")
    try:
        while True:
            topic, key, record = generate_expense()
            producer.produce(topic=topic, key=key, value=record, callback=on_delivery)
            producer.poll(0)
            print(f"[{topic}] {record}", flush=True)
            time.sleep(1)
    except KeyboardInterrupt:
        print("\nStopping POS Simulator...")
    finally:
        producer.flush()
        print("POS Simulator stopped.")


if __name__ == "__main__":
    main()
