#!/bin/bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export SPARK_HOME=$HOME/spark-3.5.7-bin-hadoop3
pkill -f expense_service.py; pkill -f kafka_to_cassandra.py
$SPARK_HOME/sbin/stop-worker.sh > /dev/null 2>&1; $SPARK_HOME/sbin/stop-master.sh > /dev/null 2>&1
$HOME/hadoop/bin/hdfs --daemon stop datanode; $HOME/hadoop/bin/hdfs --daemon stop namenode
[ -f $HOME/swe307-project3/logs/cassandra.pid ] && kill $(cat $HOME/swe307-project3/logs/cassandra.pid)
$HOME/kafka_2.13-3.9.1/bin/kafka-server-stop.sh
echo "Hepsi durduruldu."
