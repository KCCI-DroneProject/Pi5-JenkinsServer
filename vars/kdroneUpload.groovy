// 빌드 파일을 Pi5-FileServer에 <project>/<버전_빌드 번호>/<파일 경로>로 올린다. 실패하면 빌드도 실패한다.
// patterns는 archiveArtifacts처럼 쉼표로 나눈다. 없는 파일은 건너뛰고(nightly의 Debug 등), 하나도 없으면 실패한다.
//
//   kdroneUpload 'STM32-Firmware', 'build/*/KCCI-Drone.elf, build/*/KCCI-Drone.map'
def call(String project, String patterns) {
    // Pi5 주소. Jenkins 컨테이너 안이라 localhost는 안 된다.
    String fileServerUrl = 'http://10.10.16.76:8082'

    withEnv(["PROJECT=${project}", "PATTERNS=${patterns}", "FILESERVER_URL=${fileServerUrl}"]) {
        withCredentials([string(credentialsId: 'fileserver-upload-token', variable: 'UPLOAD_TOKEN')]) {
            // kdroneSh로 실행해야 실패 이유가 build.log에 남아 Slack 알림에 나온다.
            kdroneSh '''
                shopt -s nullglob globstar
                # Prepare 단계에서 바꾼 KDefine의 버전(0.2.0_57)을 폴더 이름으로 쓴다. 없으면 빌드 번호만 쓴다.
                version=$(git ls-files -z '*KDefine.h' '*KDefine.py' |
                    xargs -0 -r sed -n -E 's/.*K_[A-Z_]+_VERSION.*"([0-9._]+)".*/\\1/p' | head -n 1)
                base="$FILESERVER_URL/$PROJECT/${version:-$BUILD_NUMBER}"
                count=0
                IFS=$', \\n'
                for file in $PATTERNS; do
                    # 와일드카드가 없는 경로는 파일이 없어도 그대로 남으므로 직접 확인한다.
                    [ -f "$file" ] || continue
                    curl -fsS -m 300 --retry 3 --retry-connrefused -o /dev/null \\
                         -H "Authorization: Bearer $UPLOAD_TOKEN" -T "$file" "$base/$file" \\
                        || { echo "error: 파일서버 업로드 실패: $file"; exit 1; }
                    count=$((count + 1))
                done
                [ "$count" -gt 0 ] || { echo "error: 파일서버에 올릴 파일이 없다: $PATTERNS"; exit 1; }
                echo "파일서버에 ${count}개 업로드: $base/"
            '''
        }
    }
}
