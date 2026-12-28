FROM jenkins/jenkins:2.580.3-lts-jdk21

# 저장소를 빌드할 때 쓰는 도구. 새 도구가 필요하면 여기에 추가한다.
# g++: Pi5, gcc-arm-none-eabi와 libnewlib: STM32, jq: Slack 알림
# flex부터 python3-venv까지: ESP-IDF
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends cmake g++ gcc-arm-none-eabi jq libnewlib-arm-none-eabi libspdlog-dev libyaml-cpp-dev ninja-build \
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

# Jetson-ControllerUI 빌드용 Qt. 버전은 팀의 로컬 개발 환경과 맞춘다.
# apt의 Qt는 RPATH가 없어 cmake --install(배포)이 실패하므로 공식 ARM64 버전을 쓴다.
# 공식 버전은 Ubuntu 24.04용이라 배포 폴더도 Ubuntu 24.04(JetPack 7) 이상에서만 실행된다.
ARG QT_VERSION=6.12.1
ENV CMAKE_PREFIX_PATH=/opt/qt/${QT_VERSION}/gcc_arm64
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends libbrotli1 libdbus-1-3 libegl-dev libfontconfig1 libfreetype6 \
       libgl-dev libglib2.0-0t64 libopengl-dev libx11-6 libxkbcommon0 \
    && rm -rf /var/lib/apt/lists/* \
    && python3 -m venv /tmp/aqt \
    && /tmp/aqt/bin/pip install --no-cache-dir aqtinstall==3.3.0 \
    && cd /tmp && /tmp/aqt/bin/aqt install-qt linux_arm64 desktop ${QT_VERSION} linux_gcc_arm64 \
        --outputdir /opt/qt --archives icu qtbase qtdeclarative qtsvg \
    && rm -rf /tmp/aqt /tmp/aqtinstall.log
USER jenkins

COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt

# 시작할 때 Shared Library 'kdrone'(vars/)을 등록한다. .override라서 컨테이너를 만들 때마다 덮어쓴다.
COPY init.groovy.d/kdrone-library.groovy /usr/share/jenkins/ref/init.groovy.d/kdrone-library.groovy.override
