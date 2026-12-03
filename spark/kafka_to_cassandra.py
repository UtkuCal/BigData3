import os

from pyspark.sql import SparkSession
from pyspark.sql import functions as F

spark = (SparkSession.builder
         .appName("SWE307-KafkaToCassandra")
         .config("spark.cassandra.connection.host", "127.0.0.1")
         .config("spark.sql.session.timeZone", "Europe/Istanbul")
         .getOrCreate())
spark.sparkContext.setLogLevel("WARN")

# 1) Kafka'daki 4 departman topic'ini dinle
raw = (spark.readStream.format("kafka")
       .option("kafka.bootstrap.servers", "localhost:9092")
       .option("subscribe", "accounting,research,sales,operations")
       .option("startingOffsets", "earliest")
       .load())

# 2) CSV satirini kolonlara ayir: user_id,date_time,description,type,count,payment
#    Iki formati da okur:
#      7788,2026-11-20 12:57:33,microwave,appliances,1,274.16                 (bizim simulator)
#      7521, 2025-12-10T11:20:34.735836515, Cinema, Entertainment, 2, 80.00   (hocanin expense.csv formati)
p = F.split(F.col("value").cast("string"), ",")


def col(i):
    return F.trim(p.getItem(i))


# Tarihin ilk 19 karakteri alinir (saniye kesirleri atilir), 'T' bosluga cevrilir
ts = F.to_timestamp(F.regexp_replace(F.substring(col(1), 1, 19), "T", " "), "yyyy-MM-dd HH:mm:ss")

# Kayit kimligi topic+partition+offset'ten uretilir: Spark yeniden baslarsa ayni kayit tekrar yazilmaz
h = F.md5(F.concat_ws("-", "topic", "partition", "offset"))
record_id = F.concat_ws("-", h.substr(1, 8), h.substr(9, 4), h.substr(13, 4),
                        h.substr(17, 4), h.substr(21, 12))

expenses = (raw.select(
        col(0).cast("int").alias("user_id"),
        ts.alias("date_time"),
        record_id.alias("id"),
        F.col("topic").alias("department"),
        col(2).alias("description"),
        F.lower(col(3)).alias("type"),
        col(4).cast("int").alias("count"),
        col(5).cast("decimal(10,2)").alias("payment"))
    .where("user_id IS NOT NULL AND date_time IS NOT NULL AND payment IS NOT NULL"))


# 3) Her mikro-batch'i hemen Cassandra'ya yaz
def write_to_cassandra(batch_df, batch_id):
    batch_df.persist()
    n = batch_df.count()
    if n > 0:
        (batch_df.write.format("org.apache.spark.sql.cassandra")
         .options(keyspace="swe307", table="expenses")
         .mode("append").save())
    print(f"Batch {batch_id}: {n} kayit Cassandra'ya yazildi", flush=True)
    batch_df.unpersist()


query = (expenses.writeStream
         .foreachBatch(write_to_cassandra)
         .option("checkpointLocation", "file://" + os.path.expanduser("~/swe307-project3/checkpoints/kafka-to-cassandra"))
         .trigger(processingTime="1 second")
         .start())

query.awaitTermination()
