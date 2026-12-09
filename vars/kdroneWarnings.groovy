// build.log의 컴파일러 경고와 오류를 파일별로 정리해 빌드 화면에 보여준다 (Warnings NG).
// post의 always에서 부른다. excludes에는 뺄 파일 경로의 정규식을 넣는다.
//
//   kdroneWarnings()
//   kdroneWarnings excludes: ['.*/Drivers/.*']
def call(Map args = [:]) {
    def filters = []
    for (String pattern in args.get('excludes', [])) {
        filters << excludeFile(pattern)
    }

    // GitHub Checks로 보낼 곳이 없으므로 건너뛴다.
    recordIssues tools: [gcc(pattern: 'build.log')], filters: filters, skipPublishingChecks: true
}
