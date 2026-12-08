FROM jenkins/jenkins:2.580.3-lts-jdk21

# 저장소를 빌드할 때 쓰는 도구. 새 도구가 필요하면 여기에 추가한다. (jq는 Slack 알림용)
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends cmake g++ jq ninja-build \
    && rm -rf /var/lib/apt/lists/*
USER jenkins

COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt
