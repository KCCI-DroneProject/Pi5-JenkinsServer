FROM jenkins/jenkins:2.580.3-lts-jdk21

# 저장소를 빌드할 때 쓰는 도구. 새 도구가 필요하면 여기에 추가한다.
# g++: Pi5, gcc-arm-none-eabi와 libnewlib: STM32, jq: Slack 알림
# qt6-declarative-dev: Jetson-ControllerUI (Qt 6.8, Quick과 QuickControls2)
# flex부터 python3-venv까지: ESP-IDF
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends cmake g++ gcc-arm-none-eabi jq libnewlib-arm-none-eabi ninja-build qt6-declarative-dev \
       flex bison gperf ccache dfu-util libffi-dev libssl-dev libusb-1.0-0 python3 python3-pip python3-venv wget \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p /opt/esp && chown jenkins:jenkins /opt/esp
USER jenkins

# ESP32-S3 빌드용 ESP-IDF. 버전은 팀의 로컬 개발 환경과 맞춘다.
# Jenkinsfile에서 . "$IDF_PATH/export.sh"로 환경을 켠 뒤 idf.py를 쓴다.
ARG IDF_VERSION=v5.5.6
ENV IDF_PATH=/opt/esp/idf \
    IDF_TOOLS_PATH=/opt/esp/tools
RUN git clone --depth 1 --branch ${IDF_VERSION} --recursive --shallow-submodules \
        https://github.com/espressif/esp-idf.git ${IDF_PATH} \
    && ${IDF_PATH}/install.sh esp32s3 \
    && rm -rf ${IDF_TOOLS_PATH}/dist

COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt

# 시작할 때 Shared Library 'kdrone'(vars/)을 등록한다. .override라서 컨테이너를 만들 때마다 덮어쓴다.
COPY init.groovy.d/kdrone-library.groovy /usr/share/jenkins/ref/init.groovy.d/kdrone-library.groovy.override
