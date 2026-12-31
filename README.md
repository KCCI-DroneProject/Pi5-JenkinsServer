# Pi5-JenkinsServer

K-Drone 팀 저장소를 빌드하는 Jenkins 서버. Raspberry Pi 5에서 Docker로 실행한다.

```
GitHub ◀──30분마다 확인── Jenkins ──빌드 결과──▶ Pi5-SlackBotServer ──▶ Slack
```

## 명령

| 명령 | 설명 |
| --- | --- |
| `make up` | 빌드하고 실행 (`Dockerfile`이나 `plugins.txt`를 바꿨을 때도) |
| `make down` | 중지. 설정과 빌드 기록은 남는다 |
| `make update` | `git pull` 받고 내렸다가 다시 빌드해서 올린다 |
| `make logs` / `make status` | 로그 / 상태 보기 |
| `make password` | 처음 접속할 때 쓰는 비밀번호 보기 |

Docker 권한 오류가 나면 `sudo usermod -aG docker $USER`를 실행하고 다시 로그인한다.

## 처음 설정

1. `make up`을 실행하고 1~2분 뒤 `http://<Pi5 주소>:8081`에 접속한다.
2. `make password`로 나온 비밀번호를 입력한다.
3. **Select plugins to install**을 고르고, 위쪽의 **None**을 누른 뒤 설치한다. 필요한 플러그인은 이미 들어 있다.
4. 관리자 계정을 만든다. Jenkins URL은 `http://<Pi5 주소>:8081/`로 둔다. Slack 알림의 빌드 링크에 쓰인다.
5. **Jenkins 관리 → Credentials → System → Global credentials → Add Credentials**에서 토큰을 등록한다.

| 항목 | 값 |
| --- | --- |
| Kind | Secret text |
| Secret | Pi5-SlackBotServer `Config/config.json`의 `notify_token` |
| ID | `slackbot-notify-token` |

6. 같은 방법으로 파일서버 토큰도 등록한다. 없으면 `upload`가 있는 저장소의 빌드가 실패한다.

| 항목 | 값 |
| --- | --- |
| Kind | Secret text |
| Secret | Pi5-FileServer에서 `make token`으로 나온 값 |
| ID | `fileserver-upload-token` |

## 저장소 추가

1. 빌드할 저장소의 맨 위 폴더에 `Jenkinsfile`을 넣고 push한다. 아래 [Jenkinsfile 형식](#jenkinsfile-형식)에서 빌드 명령과 저장소 이름을 바꾼다.
2. Jenkins에서 **새로운 Item → Pipeline**을 만든다. 이름은 저장소 이름으로 한다.
3. 아래처럼 설정하고 저장한다.

| 항목 | 값 |
| --- | --- |
| Pipeline → Definition | Pipeline script from SCM |
| SCM | Git |
| Repository URL | `https://github.com/KCCI-DroneProject/<저장소>.git` |
| Credentials | 없음 (공개 저장소) |
| Branch Specifier | `*/main` |

4. **지금 빌드**를 한 번 누른다. 이때 Jenkinsfile의 빌드 시점이 Job에 등록되고, 그 뒤로는 push하면 30분 안에 빌드한다. Triggers는 화면에서 켜지 않는다.
5. 알림 받을 Slack 채널에 젬쨩을 초대하고 `/gem add`를 입력한다. 채널마다 한 번만 하면 된다.

빌드 도구(Pi5용 g++, STM32용 arm-none-eabi, ESP32-S3용 ESP-IDF, Jetson-ControllerUI용 Qt 6.12)는 Jenkins 이미지에 들어 있다. ESP-IDF는 빌드 명령에서 `. "$IDF_PATH/export.sh"`를 실행한 뒤 `idf.py`를 쓴다. 버전을 바꾸려면 `Dockerfile`의 `IDF_VERSION`이나 `QT_VERSION`을 고치고 `make update`를 실행한다.

## Jenkinsfile 형식

여러 저장소가 같이 쓰는 코드는 이 저장소의 `vars/`에 있다. Jenkins가 시작할 때 Shared Library `kdrone`으로 등록하고(`init.groovy.d/`), 빌드마다 GitHub의 main에서 받는다. 그래서 `vars/`를 고치면 push만 하면 되고 `make update`는 필요 없다.

저장소의 Jenkinsfile은 `kdronePipeline`에 빌드 명령과 설정만 넘긴다. 단계 구성, 빌드 시점, 경고 기록, Slack 알림은 `vars/kdronePipeline.groovy`가 정한다.

```groovy
@Library('kdrone') _

kdronePipeline(
    project: '<저장소 이름>',
    clean: ['build'],
    debug: '''
        cmake -S . -B build/Debug -G Ninja -DCMAKE_BUILD_TYPE=Debug
        cmake --build build/Debug
    ''',
    release: '''
        cmake -S . -B build/Release -G Ninja -DCMAKE_BUILD_TYPE=Release
        cmake --build build/Release
    ''',
    upload: 'build/*/app.elf'
)
```

| 설정 | 뜻 | 기본값 |
| --- | --- | --- |
| `project` | 알림 제목. `/gem add`로 추가한 이름과 같아야 한다 | 필수 |
| `debug`, `release` | 각 빌드의 bash 명령. 한 줄이라도 실패하면 멈춘다. 없는 쪽은 건너뛴다 | 없음 |
| `test` | 검사, 테스트의 bash 명령. 빌드 다음에 매번 돈다 | 없음 |
| `clean` | 빌드 전에 지울 폴더 | 없음 |
| `upload` | 성공하면 Jenkins에 보관하고 Pi5-FileServer에 올릴 파일 | 없음 |
| `warningExcludes` | 경고 목록에서 뺄 경로 정규식 | 없음 |
| `timeout` | 빌드 제한 시간(분) | `15` |
| `poll` | GitHub 변경 확인 주기 | `'H/30 * * * *'` |
| `nightly` | 정기 빌드 시각. `''`이면 끈다 | `'H 3 * * *'` (새벽 3시쯤) |

- push로 시작한 빌드는 Debug와 Release를 모두 빌드한다. nightly는 Release만 빌드하고, Release가 없으면 Debug를 빌드한다.
- 서브모듈은 저장소에 고정된 커밋으로 받는다. 서브모듈도 공개 저장소여야 한다.
- 컴파일러 경고는 빌드 화면의 **GNU C Compiler Warnings**에서 파일별로 본다.
- Slack에는 시작과 결과를 알린다. 실패하면 오류 줄과 GitHub 링크를 함께 보낸다.
- `KDefine.h`, `KDefine.py`의 `K_*_VERSION` 뒤에 빌드 번호를 붙여 빌드한다. (`0.2.0` → `0.2.0_57`) 저장소의 파일은 바뀌지 않는다.
- `upload` 파일은 `http://<Pi5 주소>:8082/<project>/<버전_빌드 번호>/`에서 받는다. `KDefine`에 버전이 없으면 버전 대신 빌드 번호만 쓴다. 업로드에 실패하면 빌드도 실패한다.
- `build/Release`, `build/Debug` 바로 아래의 `upload` 파일은 `<project>_<버전_빌드 번호>`로 이름을 바꿔 올린다. (`KCCI-Drone.elf` → `STM32-Firmware_0.2.0_57.elf`) 확장자가 같은 파일이 한 폴더에 둘이면 이름이 겹쳐 실패한다. `.json`과 하위 폴더의 파일은 이름을 바꾸지 않는다.
- Pi5 IP, 포트, 빌드 보관 개수, 위 표의 `timeout`, `poll`, `nightly` 기본값은 `vars/kdroneConfig.groovy`에 있다. 주소가 바뀌면 그 파일만 고친다. 컨테이너 안의 `localhost`는 Jenkins 자신이라 쓸 수 없다.

## 주의

- 저장소가 공개되어 있으므로 토큰과 비밀번호를 커밋하지 않는다. Jenkins의 Credentials에만 넣는다.
- HTTP만 지원하므로 인터넷에 직접 열지 않는다.
- 포크에서 온 PR은 빌드하지 않는다. 외부인의 코드가 이 서버에서 실행될 수 있다.
- `vars/`의 코드는 Jenkins 샌드박스 밖에서 실행된다. 이 저장소에 push할 수 있으면 Jenkins에서 무엇이든 실행할 수 있다.
- `vars/`에 실수가 들어가면 모든 저장소의 빌드가 함께 깨진다. 고친 뒤 한 저장소에서 **지금 빌드**로 먼저 확인한다.
- `docker compose down -v`는 계정, Job, 빌드 기록을 모두 지운다.
