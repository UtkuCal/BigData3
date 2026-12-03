"""
SWE307 Project 3 - Spark Expense Service (task 2)

Spring Boot controller'i bu servise HTTP istegi atar.
Spark, Cassandra'daki harcamalari okur, toplami hesaplar ve JSON olarak doner.

  GET /totals          -> tum kullanicilarin toplam harcamasi
  GET /total/<empno>   -> tek kullanicinin toplami + son harcamalari

Calistirma:
  spark-submit --packages com.datastax.spark:spark-cassandra-connector_2.12:3.5.1 expense_service.py
"""
import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from pyspark.sql import SparkSession
from pyspark.sql import functions as F

PORT = 5050

spark = (SparkSession.builder
         .appName("SWE307-ExpenseService")
         .config("spark.cassandra.connection.host", "127.0.0.1")
         .config("spark.sql.session.timeZone", "Europe/Istanbul")
         .getOrCreate())
spark.sparkContext.setLogLevel("WARN")

spark_lock = threading.Lock()


def expenses_df():
    return (spark.read.format("org.apache.spark.sql.cassandra")
            .options(keyspace="swe307", table="expenses")
            .load())


def totals_all():
    rows = (expenses_df()
            .groupBy("user_id")
            .agg(F.sum("payment").alias("total"), F.count("*").alias("cnt"))
            .collect())
    return {str(r["user_id"]): {"total": round(float(r["total"] or 0), 2), "count": r["cnt"]}
            for r in rows}


def total_for(user_id, last_n=20):
    # user_id partition key oldugu icin filtre Cassandra'ya iner (sadece o partition okunur)
    df = expenses_df().where(F.col("user_id") == user_id)
    agg = df.agg(F.sum("payment").alias("total"), F.count("*").alias("cnt")).first()
    recent = (df.orderBy(F.col("date_time").desc()).limit(last_n)
              .select(F.date_format("date_time", "yyyy-MM-dd HH:mm:ss").alias("date_time"),
                      "description", "type", "count", "payment")
              .collect())
    return {
        "user_id": user_id,
        "total": round(float(agg["total"] or 0), 2),
        "count": agg["cnt"],
        "recent": [{"date_time": r["date_time"], "description": r["description"],
                    "type": r["type"], "count": r["count"],
                    "payment": round(float(r["payment"]), 2)} for r in recent],
    }


class Handler(BaseHTTPRequestHandler):
    def _send(self, code, body):
        data = json.dumps(body).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        parts = [p for p in self.path.split("?")[0].split("/") if p]
        try:
            with spark_lock:
                if parts == ["totals"]:
                    return self._send(200, totals_all())
                if len(parts) == 2 and parts[0] == "total" and parts[1].isdigit():
                    return self._send(200, total_for(int(parts[1])))
            self._send(404, {"error": "use /totals or /total/<empno>"})
        except Exception as e:  # Spark/Cassandra hatasi controller'a duzgun donsun
            self._send(500, {"error": str(e)})

    def log_message(self, fmt, *args):
        print("[expense-service] " + fmt % args, flush=True)


if __name__ == "__main__":
    totals_all()  # ilk istek yavas olmasin diye Spark'i isit
    print(f"Expense service hazir: http://localhost:{PORT}/totals", flush=True)
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
