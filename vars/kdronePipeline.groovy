// 모든 저장소가 같이 쓰는 파이프라인. 저장소의 Jenkinsfile은 빌드 명령과 설정만 넘긴다.
//
//   @Library('kdrone') _
//   kdronePipeline(
//       project: 'STM32-Firmware',                  // 필수. 알림 제목이자 /gem add로 추가한 이름
//       clean: ['build'],                           // 빌드 전에 지울 폴더
//       debug: '''
//           cmake --preset Debug
//           cmake --build --preset Debug
//       ''',                                        // Debug 빌드 명령 (bash). 없으면 건너뛴다
//       release: '''
//           cmake --preset Release
//           cmake --build --preset Release
//       ''',                                        // Release 빌드 명령 (bash). 없으면 건너뛴다
//       test: 'ctest --test-dir build/Debug',       // 검사, 테스트 명령 (bash). 빌드 다음에 매번 돈다. 없으면 건너뛴다
//       upload: 'build/*/KCCI-Drone.elf',           // 성공하면 Jenkins에 보관하고 파일서버에 올릴 파일
//       warningExcludes: ['.*/Drivers/.*'],         // 경고 목록에서 뺄 경로 정규식
//       timeout: 10                                 // 분. 기본 15
//   )
//
// 빌드 시점
//   push: 30분마다 GitHub을 확인해 바뀌었으면 Debug와 Release를 모두 빌드한다. (poll: 로 바꾼다)
//   nightly: 매일 새벽 3시쯤 Release만 빌드한다. Release가 없으면 Debug를 빌드한다. (nightly: 로 바꾸고 ''이면 끈다)
def call(Map config) {
    String project = config.project
    if (!project) {
        error 'kdronePipeline: project가 필요하다.'
    }
    Map defaults = kdroneConfig()

    pipeline {
        agent any

        options {
            disableConcurrentBuilds()
            buildDiscarder(logRotator(numToKeepStr: defaults.keepBuilds))
            timeout(time: config.timeout ?: defaults.timeout, unit: 'MINUTES')
        }

        triggers {
            pollSCM(config.containsKey('poll') ? config.poll : defaults.poll)
            cron(config.containsKey('nightly') ? config.nightly : defaults.nightly)
        }

        stages {
            stage('Prepare') {
                steps {
                    kdroneNotify project, 'started'
                    script {
                        for (String path in (config.clean ?: [])) {
                            dir(path) {
                                deleteDir()
                            }
                        }
                    }
                    // Debug와 Release 출력을 모두 모아 경고를 기록한다. 여기서 한 번만 비운다.
                    writeFile file: 'build.log', text: ''
                    // Jenkins의 기본 체크아웃은 서브모듈을 받지 않는다. 저장소에 고정된 커밋으로 맞추며, 서브모듈이 없으면 아무 일도 하지 않는다.
                    kdroneSh 'git submodule update --init --recursive --force'
                    // KDefine의 K_*_VERSION 뒤에 빌드 번호를 붙인다. "0.2.0" -> "0.2.0_57"
                    // 작업 폴더에서만 바뀌고, 다음 빌드의 체크아웃 때 원래대로 돌아온다.
                    sh '''#!/bin/bash
                        set -eo pipefail
                        git ls-files -z '*KDefine.h' '*KDefine.py' |
                            xargs -0 -r sed -i -E "s/(K_[A-Z_]+_VERSION.*\\"[0-9.]+)\\"/\\1_${BUILD_NUMBER}\\"/"
                    '''
                }
            }

            stage('Debug') {
                // nightly(cron으로 시작한 빌드)는 Release만 빌드한다.
                when {
                    expression {
                        boolean nightly = !currentBuild.getBuildCauses('hudson.triggers.TimerTrigger$TimerTriggerCause').isEmpty()
                        return (config.debug as boolean) && !(nightly && config.release)
                    }
                }
                steps {
                    kdroneSh config.debug
                }
            }

            stage('Release') {
                when {
                    expression { config.release as boolean }
                }
                steps {
                    kdroneSh config.release
                }
            }

            stage('Test') {
                when {
                    expression { config.test as boolean }
                }
                steps {
                    kdroneSh config.test
                }
            }

            // 앞 단계가 모두 성공해야 실행된다. 업로드에 실패하면 빌드도 실패한다.
            stage('Upload') {
                when {
                    expression { config.upload as boolean }
                }
                steps {
                    kdroneUpload project, config.upload
                }
            }
        }

        post {
            always {
                kdroneWarnings excludes: config.warningExcludes ?: []
            }
            // cleanup은 always보다 나중에 실행되므로 경고 기록까지 반영된 최종 결과를 알린다.
            cleanup {
                kdroneNotify project
            }
        }
    }
}
