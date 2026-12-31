// 빌드 파일을 Pi5-FileServer에 <project>/<버전_빌드 번호>/<파일 경로>로 올리고 Jenkins에도 보관한다. 실패하면 빌드도 실패한다.
// build/Release, build/Debug 바로 아래의 파일은 이름을 <project>_<버전_빌드 번호>로 바꾼다. (json은 그대로 둔다)
//   build/Release/KCCI-Drone.elf -> build/Release/STM32-Firmware_0.2.0_57.elf
// patterns는 archiveArtifacts처럼 쉼표로 나눈다. 업로드가 끝나면 버전 폴더에 manifest.json을 게시한다.
//
//   kdroneUpload 'STM32-Firmware', 'build/*/KCCI-Drone.elf, build/*/KCCI-Drone.map'
def call(String project, String patterns) {
    String fileServerUrl = kdroneConfig().fileServerUrl

    boolean nightly = !currentBuild.getBuildCauses('hudson.triggers.TimerTrigger$TimerTriggerCause').isEmpty()
    withEnv(["PROJECT=${project}", "PATTERNS=${patterns}", "FILESERVER_URL=${fileServerUrl}", "NIGHTLY=${nightly}"]) {
        withCredentials([string(credentialsId: 'fileserver-upload-token', variable: 'UPLOAD_TOKEN')]) {
            // kdroneSh로 실행해야 실패 이유가 build.log에 남아 Slack 알림에 나온다.
            kdroneSh '''
                shopt -s nullglob globstar
                # Prepare 단계에서 바꾼 KDefine의 버전(0.2.0_57)을 폴더 이름으로 쓴다. 없으면 빌드 번호만 쓴다.
                version=$(git ls-files -z '*KDefine.h' '*KDefine.py' |
                    xargs -0 -r sed -n -E 's/.*K_[A-Z_]+_VERSION.*"([0-9._]+)".*/\\1/p' | head -n 1)
                version=${version:-$BUILD_NUMBER}
                base="$FILESERVER_URL/$PROJECT/$version"

                # 정기 빌드에서 생략한 Debug만 건너뛴다. 나머지는 패턴마다 파일이 있어야 한다.
                IFS=', ' read -ra patterns <<< "${PATTERNS//$'\\n'/ }"
                files=()
                for pattern in "${patterns[@]}"; do
                    [[ "$NIGHTLY" == true && "$pattern" == build/Debug/* && ! -d build/Debug ]] && continue
                    matches=( $pattern )
                    if (( ${#matches[@]} == 0 )); then
                        echo "error: 업로드할 파일이 없다: $pattern"
                        exit 1
                    fi
                    for file in "${matches[@]}"; do
                        [[ -f "$file" && -s "$file" ]] || { echo "error: 파일이 없거나 비어 있다: $file"; exit 1; }
                        files+=("$file")
                    done
                done
                (( ${#files[@]} > 0 )) || { echo "error: 파일서버에 올릴 파일이 없다: $PATTERNS"; exit 1; }

                # 원본 이름은 빌드 도구가 쓰므로 upload/에 복사해 바꾼다.
                rm -rf upload
                staged=()
                renames=()
                for file in "${files[@]}"; do
                    target="$file"
                    if [[ "$file" =~ ^build/(Release|Debug)/[^/]+$ && "$file" != *.json ]]; then
                        name="${file##*/}"
                        case "$name" in
                            *.tar.gz) extension=.tar.gz ;;
                            *.*) extension=".${name##*.}" ;;
                            *) extension= ;;
                        esac
                        target="${file%/*}/${PROJECT}_$version$extension"
                        renames+=(-e "s|\\"$name\\"|\\"${target##*/}\\"|g")
                    fi
                    [[ ! -e "upload/$target" ]] || { echo "error: 업로드할 이름이 겹친다: $file -> $target"; exit 1; }
                    mkdir -p "upload/${target%/*}"
                    cp -p "$file" "upload/$target"
                    staged+=("$target")
                done
                cd upload
                # ESP32의 flasher_args.json은 앱 파일 이름을 담고 있어 같이 바꿔야 플래시할 수 있다.
                for file in "${staged[@]}"; do
                    if [[ "$file" == *.json ]] && (( ${#renames[@]} > 0 )); then
                        sed -i "${renames[@]}" "$file"
                    fi
                done
                files=("${staged[@]}")

                # 같은 버전을 다시 쓰면 이전 manifest가 업로드 도중에도 노출된다.
                status=$(curl -sS -I -m 15 -o /dev/null -w '%{http_code}' "$base/manifest.json")
                [[ "$status" == 404 ]] || { echo "error: 게시된 버전이거나 확인 실패 ($status): $base"; exit 1; }

                manifest=$(mktemp)
                trap 'rm -f "$manifest"' EXIT
                commit=$(git rev-parse HEAD)
                sha256sum "${files[@]}" | jq -Rn --arg project "$PROJECT" --arg version "$version" --arg commit "$commit" \\
                    '{project: $project, version: $version, commit: $commit,
                      files: [inputs | split("  ") | {sha256: .[0], path: .[1]}]}' > "$manifest"

                upload() {
                    local status
                    status=$(curl -fsS -m 300 --retry 3 --retry-connrefused -o /dev/null -w '%{http_code}' \\
                        -H "Authorization: Bearer $UPLOAD_TOKEN" -T "$1" "$base/$2") \\
                        || { echo "error: 파일서버 업로드 실패: $2"; exit 1; }
                    [[ "$status" == 2?? ]] || { echo "error: 파일서버 응답 오류 ($status): $2"; exit 1; }
                }

                # 대시보드는 모든 파일이 올라간 뒤 마지막으로 게시한 manifest만 읽는다.
                for file in "${files[@]}"; do
                    upload "$file" "$file"
                done
                upload "$manifest" manifest.json
                echo "파일서버에 ${#files[@]}개 업로드: $base/"
            '''
        }
    }
    dir('upload') {
        archiveArtifacts artifacts: '**', fingerprint: true
    }
}
