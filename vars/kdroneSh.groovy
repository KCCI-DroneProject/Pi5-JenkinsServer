// 명령을 bash로 실행하고 출력을 build.log에도 이어 붙인다.
// 빌드가 실패하면 kdroneNotify가 build.log에서 오류 줄을 뽑아 Slack으로 보내고,
// kdroneWarnings가 build.log에서 컴파일러 경고를 모은다.
//
//   kdroneSh '''
//       cmake --preset Debug
//       cmake --build --preset Debug
//   '''
//
// 줄 하나가 실패하면 바로 멈춘다. build.log는 빌드 처음에 비운다 (writeFile file: 'build.log', text: '').
def call(String command) {
    // pipefail이 없으면 빌드가 실패해도 tee 때문에 성공으로 끝난다.
    sh """#!/bin/bash
        set -eo pipefail
        {
${command}
        } 2>&1 | tee -a build.log
    """
}
