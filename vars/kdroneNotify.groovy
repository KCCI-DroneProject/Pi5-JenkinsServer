// 빌드 상태를 Pi5-SlackBotServer로 보내 Slack에 올린다. 시작 알림에는 직전 빌드 이후의 커밋 목록을, 실패 알림에는 build.log의 오류 줄을 함께 보낸다.
// project는 알림 제목에 보이는 이름이자 /gem add로 추가한 이름이다.
//
//   kdroneNotify 'STM32-Firmware', 'started'   // 첫 stage의 맨 앞: 빌드 시작 알림
//   kdroneNotify 'STM32-Firmware'              // post의 cleanup: 최종 결과 알림
//
// 결과 알림은 cleanup에서 부른다. cleanup은 success보다 나중에 실행되므로 산출물 보관 실패까지 반영된다.
def call(String project, String status = null) {
    // Pi5 주소. Jenkins 컨테이너 안이라 localhost는 안 된다.
    String slackbotUrl = 'http://10.10.16.76:8080'

    // Groovy 값은 환경 변수로 넘기고 sh는 ''' 문자열로 써서 셸이 변수를 풀게 한다.
    // (토큰과 사용자 입력이 Groovy 문자열에 섞이지 않음)
    withEnv(["BUILD_STATUS=${status ?: currentBuild.currentResult}", "PROJECT=${project}", "SLACKBOT_URL=${slackbotUrl}"]) {
        withCredentials([string(credentialsId: 'slackbot-notify-token', variable: 'NOTIFY_TOKEN')]) {
            sh '''#!/bin/bash
                message=""
                if [ "$BUILD_STATUS" = started ]; then
                    max_commits=10
                    # 첫 빌드이거나 force push로 직전 커밋이 사라졌으면 최신 커밋만 보낸다. 새 커밋이 없는 정기 빌드는 목록이 빈다.
                    if git cat-file -e "${GIT_PREVIOUS_COMMIT:-}^{commit}" 2>/dev/null; then
                        range=("$GIT_PREVIOUS_COMMIT..$GIT_COMMIT")
                    else
                        range=(-n 1 "$GIT_COMMIT")
                    fi
                    count=$(git rev-list --no-merges "${range[@]}" | wc -l)
                    message=$(git log --no-merges --format='• %h %s (%an)' "${range[@]}" | head -n "$max_commits" | head -c 3500 | iconv -c -f UTF-8 -t UTF-8)
                    if [ "$count" -gt "$max_commits" ]; then
                        message+=$(printf '\\n외 %d개' "$((count - max_commits))")
                    fi
                fi
                if [ "$BUILD_STATUS" = FAILURE ] && [ -f build.log ]; then
                    # 오류 줄과 바로 아래 설명만 뽑는다. 없으면 로그 끝부분을 보낸다.
                    # 작업 폴더 경로를 지워야 봇이 저장소 기준 경로로 GitHub 링크를 건다.
                    errors=$(grep -E -A 3 'error:|CMake Error|undefined reference|multiple definition' build.log || tail -n 20 build.log)
                    errors=$(printf '%s' "${errors//"$WORKSPACE/"/}" | head -c 3500 | iconv -c -f UTF-8 -t UTF-8)
                    message=$(printf '```\\n%s\\n```' "$errors")
                fi

                # last_success_commit: 마지막 성공 이후의 변경을 찾을 때 쓴다. 봇은 아직 읽지 않는다.
                jq -n --arg status "$BUILD_STATUS" --arg project "$PROJECT" --arg branch "${GIT_BRANCH#origin/}" \
                      --arg commit "${GIT_COMMIT:-}" --arg repo "${GIT_URL:-}" --arg last "${GIT_PREVIOUS_SUCCESSFUL_COMMIT:-}" \
                      --arg url "$BUILD_URL" --arg message "$message" \
                      '{type:"build", status:($status|ascii_downcase), project:$project, branch:$branch, commit:$commit, repo:$repo, last_success_commit:$last, url:$url, message:$message}' |
                curl -fsS -m 10 -X POST "$SLACKBOT_URL/notify" \
                     -H "Authorization: Bearer $NOTIFY_TOKEN" \
                     -H "Content-Type: application/json" \
                     --data-binary @- || echo "Slack 알림 전송 실패 (빌드 결과에는 영향 없음)"

                # 지난 빌드의 오류가 다음 알림에 섞이지 않게 지운다. (체크아웃 실패 등)
                rm -f build.log
            '''
        }
    }
}
