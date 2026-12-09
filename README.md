# Pi5-JenkinsServer

K-Drone 팀 저장소를 빌드하는 Jenkins 서버. Raspberry Pi 5에서 Docker로 실행한다.

```
GitHub ◀──2분마다 확인── Jenkins ──빌드 결과──▶ Pi5-SlackBotServer ──▶ Slack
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

## 저장소 추가

1. 빌드할 저장소의 맨 위 폴더에 `Jenkinsfile`을 넣고 push한다. [예시](https://github.com/KCCI-DroneProject/Pi5-SlackBotServer/blob/main/deploy/Jenkinsfile)에서 `SLACKBOT_URL`, `PROJECT`, 빌드 명령을 바꾼다.
2. Jenkins에서 **새로운 Item → Pipeline**을 만든다. 이름은 저장소 이름으로 한다.
3. 아래처럼 설정하고 저장한다.

| 항목 | 값 |
| --- | --- |
| Triggers → Poll SCM | `H/2 * * * *` |
| Pipeline → Definition | Pipeline script from SCM |
| SCM | Git |
| Repository URL | `https://github.com/KCCI-DroneProject/<저장소>.git` |
| Credentials | 없음 (공개 저장소) |
| Branch Specifier | `*/main` |

4. **지금 빌드**를 한 번 누른다. 그 뒤로는 push하면 2분 안에 빌드한다.
5. 알림 받을 Slack 채널에 젬쨩을 초대하고 `/gem add`를 입력한다. 채널마다 한 번만 하면 된다.

빌드 도구(Pi5용 g++, STM32용 arm-none-eabi, ESP32-S3용 ESP-IDF)는 Jenkins 이미지에 들어 있다. ESP-IDF는 Jenkinsfile에서 `. "$IDF_PATH/export.sh"`를 실행한 뒤 `idf.py`를 쓴다. 버전을 바꾸려면 `Dockerfile`의 `IDF_VERSION`을 고치고 `make update`를 실행한다.

`SLACKBOT_URL`에는 `localhost`가 아니라 Pi5의 주소를 쓴다. 컨테이너 안의 `localhost`는 Jenkins 자신이다.

## 주의

- 저장소가 공개되어 있으므로 토큰과 비밀번호를 커밋하지 않는다. Jenkins의 Credentials에만 넣는다.
- HTTP만 지원하므로 인터넷에 직접 열지 않는다.
- 포크에서 온 PR은 빌드하지 않는다. 외부인의 코드가 이 서버에서 실행될 수 있다.
- `docker compose down -v`는 계정, Job, 빌드 기록을 모두 지운다.
