# Fridge Wizard BFF konteyner imajı (issue #1, ADR-0009).
#
# Çok aşamalı: derleme JDK'sı çalışma zamanı imajına sızmaz. Sonuç imaj yalnız
# JRE + uygulama dağıtımını taşır.
#
# ADR-0006 Karar 5 kısıtı korunur: imaj hosting'e özgü hiçbir şey bilmez.
# Port `PORT` ortam değişkeninden okunur (Cloud Run, Fly.io ve Railway'in
# ortak sözleşmesi), yapılandırmanın tamamı ortam değişkenidir.

# ---- Derleme aşaması ----
FROM eclipse-temurin:17-jdk-alpine AS build

WORKDIR /workspace

# Gradle sarmalayıcısı ve derleme betikleri kaynaklardan önce kopyalanır:
# kaynak değişse bile bağımlılık çözümü katmanı önbellekten gelir.
#
# Kök `settings.gradle.kts` Android modüllerini de içerdiğinden ve Gradle 9
# dizini olmayan projelerde derlemeyi kırdığından konteynere yalnızca `:shared`
# ve `:backend`'i tanımlayan `backend/docker/settings.gradle.kts` kopyalanır.
# `:shared` modülü `fridgewizard.jvm.library` convention plugin'ini uyguladığı
# için `build-logic` de derleme bağlamına alınır (ADR-0017).
COPY gradlew ./
RUN chmod +x gradlew
COPY gradle ./gradle
COPY gradle.properties build.gradle.kts ./
COPY backend/docker/settings.gradle.kts ./settings.gradle.kts
COPY build-logic ./build-logic
COPY shared/build.gradle.kts ./shared/
COPY backend/build.gradle.kts ./backend/

COPY shared/src ./shared/src
COPY backend/src ./backend/src

# `installDist` application plugin'inin çıktısıdır: başlatma betiği + jar'lar.
# Test koşulmaz; testler CI'da zaten koştu ve imaj derlemesini yavaşlatırlar.
RUN ./gradlew --no-daemon :backend:installDist -x test

# ---- Çalışma zamanı aşaması ----
FROM eclipse-temurin:17-jre-alpine

# Root olarak çalışmaz: konteyner kaçışı durumunda ayrıcalık kazancını sınırlar.
RUN addgroup -S bff && adduser -S -G bff bff

WORKDIR /app
COPY --from=build /workspace/backend/build/install/backend ./

USER bff

# Belgeleyici; gerçek port `PORT` ortam değişkeninden gelir.
EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"

# Not: `-XX:+UseSerialGC` küçük konteynerlerde açılışı hızlandırır ve bellek
# ayak izini düşürür; soğuk başlangıç ADR-0009'da kabul edilmiş bir risktir ve
# burada elden geldiğince küçültülür.
#
# `-XX:+ExitOnOutOfMemoryError`: bellek taşması (OOM) sonrasında JVM yarı canlı
# kalıp sağlık kontrolü isteklerine yanıt vermeyi sürdürebilir; sürecin hemen
# çıkması Cloud Run'ın bozuk örneği yenisiyle değiştirmesini sağlar.

ENTRYPOINT ["./bin/backend"]
