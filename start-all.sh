#!/bin/bash
# SWE307 Project 3 - tum servisleri arka planda baslatir
# Spark standalone kume: 1 Master + 1 Worker
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export SPARK_HOME=$HOME/spark-3.5.7-bin-hadoop3 HADOOP_HOME=$HOME/hadoop CASSANDRA_HOME=$HOME/cassandra
export HADOOP_CONF_DIR=$HADOOP_HOME/etc/hadoop
export PATH=$JAVA_HOME/bin:$SPARK_HOME/bin:$HADOOP_HOME/bin:$CASSANDRA_HOME/bin:$PATH
export PYSPARK_PYTHON=$HOME/.local/share/uv/python/cpython-3.12-linux-x86_64-gnu/bin/python3.12
export SPARK_LOCAL_IP=127.0.0.1
P=$HOME/swe307-project3; L=$P/logs; mkdir -p $L
PKG_KAFKA=org.apache.spark:spark-sql-kafka-0-10_2.12:3.5.7
PKG_CASS=com.datastax.spark:spark-cassandra-connector_2.12:3.5.1
MASTER=spark://localhost:7077
wait_port() { echo -n "  $1 bekleniyor"; until (echo > /dev/tcp/127.0.0.1/$2) 2>/dev/null; do echo -n "."; sleep 2; done; echo " OK"; }

echo "1) Kafka";     nohup $HOME/kafka_2.13-3.9.1/bin/kafka-server-start.sh $HOME/kafka_2.13-3.9.1/config/kraft/server.properties > $L/kafka.log 2>&1 &
echo "2) Cassandra"; cassandra -p $L/cassandra.pid > $L/cassandra.log 2>&1
echo "3) HDFS";      hdfs --daemon start namenode; hdfs --daemon start datanode
wait_port Kafka 9092; wait_port Cassandra 9042; wait_port HDFS 9870; hdfs dfsadmin -safemode wait > /dev/null

echo "4) Spark Master + Worker"
$SPARK_HOME/sbin/start-master.sh --host localhost --port 7077 --webui-port 8090 > /dev/null
wait_port "Spark Master" 7077
$SPARK_HOME/sbin/start-worker.sh $MASTER --webui-port 8091 > /dev/null
sleep 5

echo "5) Spark: Kafka -> Cassandra"
nohup spark-submit --master $MASTER --total-executor-cores 2 --executor-memory 1g \
  --packages $PKG_KAFKA,$PKG_CASS $P/spark/kafka_to_cassandra.py > $L/spark-stream.log 2>&1 &
echo "6) Spark: toplam harcama servisi"
nohup spark-submit --master $MASTER --total-executor-cores 2 --executor-memory 1g \
  --packages $PKG_CASS $P/spark/expense_service.py > $L/spark-service.log 2>&1 &
wait_port "Spark servisi" 5050
echo; echo "Hepsi hazir. Spark Master arayuzu: http://127.0.0.1:8090"
echo "Simulator (ayri terminalde): ~/swe307-project3/venv/bin/python ~/swe307-project3/pos-simulator/pos_simulator.py"
echo "Web uygulamasi (ayri terminalde): cd ~/swe307-project3/webapp && read -s -p 'MySQL sifresi: ' P; echo; SPRING_DATASOURCE_PASSWORD=\"\$P\" java -jar target/project3-webapp-1.0.0.jar"
