// 공용 파이프라인의 설정. 주소와 기본값은 여기서만 고친다.
// 이 저장소는 공개되어 있으므로 토큰은 넣지 않는다. 토큰은 Jenkins의 Credentials에 둔다.
//
//   kdroneConfig().slackbotUrl
def call() {
    // Pi5 주소. Jenkins 컨테이너 안이라 localhost는 안 된다.
    String pi5 = '10.10.16.76'

    return [
        slackbotUrl  : "http://${pi5}:8080",
        fileServerUrl: "http://${pi5}:8082",

        // 저장소마다 남길 빌드 수. 넘으면 오래된 빌드의 로그와 결과물을 지운다.
        keepBuilds   : '3',

        // 아래는 기본값. 저장소의 Jenkinsfile에서 같은 이름으로 바꿀 수 있다.
        timeout      : 15,               // 빌드 제한 시간(분)
        poll         : 'H/30 * * * *',   // GitHub 변경 확인 주기
        nightly      : 'H 3 * * *'       // 정기 빌드 시각
    ]
}
