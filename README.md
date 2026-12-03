# SWE307 Big Data – Project 3: Real-Time Employee Expense Pipeline

A single-node big data pipeline that streams point-of-sale expenses through
**Kafka → Spark → Cassandra** and shows them, together with personnel data from
**MySQL** and photos from **HDFS**, in a **Spring Boot** web page.
No containers are used; every component runs natively (WSL 2 / Ubuntu).

## Architecture

```
 POS Simulator ──► Kafka (4 department topics)
                        │
                        ▼
              Spark Structured Streaming ──► Cassandra (swe307.expenses)
                                                   │
                     Spark expense service ◄───────┘
                      (HTTP :5050, totals)
                              ▲
 Browser ──► Spring Boot app ─┼──► MySQL (emp, dept)   ← cached in Redis
                              └──► HDFS  (photos)      ← cached by the browser
```

| Component | Role |
|---|---|
| `pos-simulator/` | Standalone Python producer. Sends `user_id,date_time,description,type,count,payment` to the employee's department topic (`accounting`, `research`, `sales`, `operations`). |
| `spark/kafka_to_cassandra.py` | Task 1: reads all four topics and writes each record to Cassandra immediately (1 s trigger). |
| `spark/expense_service.py` | Task 2: small HTTP service; on request, Spark reads Cassandra and returns the total expense per employee. |
| `webapp/` | Spring Boot + Thymeleaf. Shows photo, name, manager, salary, commission, department and live total expense. |
| `sql/` | MySQL dump (`schema.sql`) and Cassandra schema (`cassandra.cql`). |

## Design notes

- **Idempotent writes:** each Cassandra row id is derived from `md5(topic-partition-offset)`.
  If Spark restarts and re-reads messages, rows are overwritten instead of duplicated.
- **Query-driven Cassandra model:** partition key `user_id`, clustering `date_time DESC`,
  so one employee's expenses are read from a single partition.
- **Caching:** small MySQL results are cached in Redis (10 min TTL). Photos are *not*
  stored in Redis; HDFS stays their source and the browser caches them (`Cache-Control`).
- **Fault tolerance:** the web app calls Spark with timeouts; if Spark is down the page
  still loads and shows "Spark service not reachable".
- **Least privilege:** the web app connects to MySQL as a read-only user.

## Tech stack

Java 17 · Spring Boot 3.5 · Kafka 3.9 (KRaft) · Spark 3.5.7 (standalone, PySpark) ·
Cassandra 5.0 · Hadoop 3.4 (HDFS) · MySQL 8.4 · Redis 8 · Python 3.12

## Setup (once)

The scripts expect Kafka, Spark, Hadoop and Cassandra under `$HOME`
(`kafka_2.13-3.9.1`, `spark-3.5.7-bin-hadoop3`, `hadoop`, `cassandra`).
Adjust the paths in `start-all.sh` / `stop-all.sh` if yours differ. Also update
`PYSPARK_PYTHON` in `start-all.sh` and the checkpoint path in `spark/kafka_to_cassandra.py`.

1. **Kafka topics**
   ```bash
   for t in accounting research sales operations; do
     ~/kafka_2.13-3.9.1/bin/kafka-topics.sh --create --topic $t \
       --bootstrap-server localhost:9092 --partitions 1 --replication-factor 1
   done
   ```
2. **Cassandra schema**: `cqlsh -f sql/cassandra.cql`
3. **MySQL data and read-only user**
   ```sql
   SOURCE sql/schema.sql;
   CREATE USER 'swe307app'@'localhost' IDENTIFIED BY '<password>';
   GRANT SELECT ON swe307_project3.* TO 'swe307app'@'localhost';
   ```
4. **Photos in HDFS** (file names match the `img` column, e.g. `scott.jpg`)
   ```bash
   hdfs dfs -mkdir -p /swe307/images
   hdfs dfs -put <photo-folder>/*.jpg /swe307/images/
   ```
5. **Python environment** (for the simulator)
   ```bash
   python3 -m venv venv
   venv/bin/pip install -r pos-simulator/requirements.txt
   ```
6. **Redis**: `sudo apt install redis-server`
7. **Web app build**: `cd webapp && mvn -DskipTests package`

## Run

```bash
./start-all.sh                                   # Kafka, Cassandra, HDFS, Spark cluster + both Spark jobs
venv/bin/python pos-simulator/pos_simulator.py   # in a second terminal
cd webapp && read -s -p "MySQL password: " P; echo; \
  SPRING_DATASOURCE_PASSWORD="$P" java -jar target/project3-webapp-1.0.0.jar   # third terminal
```

Open http://127.0.0.1:8080 (Spark Master UI: http://127.0.0.1:8090).
Stop everything with `./stop-all.sh`.

## Possible improvements

- Maintain per-employee totals during streaming (e.g. a `user_totals` table) instead of
  aggregating the whole `expenses` table on each request.
- Store the Spark checkpoint in HDFS instead of the local disk.
