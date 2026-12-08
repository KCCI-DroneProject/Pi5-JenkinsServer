FROM jenkins/jenkins:2.580.3-lts-jdk21

# 저장소를 빌드할 때 쓰는 도구. 새 도구가 필요하면 여기에 추가한다.
# g++: Pi5, gcc-arm-none-eabi와 libnewlib: STM32, jq: Slack 알림
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends cmake g++ gcc-arm-none-eabi jq libnewlib-arm-none-eabi ninja-build \
    && rm -rf /var/lib/apt/lists/*
USER jenkins

COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt
