// Jenkins가 시작할 때 이 저장소의 vars/를 Shared Library 'kdrone'으로 등록한다.
// Jenkinsfile에서 @Library('kdrone') _ 로 불러 kdroneSh, kdroneWarnings, kdroneNotify를 쓴다.
// 라이브러리는 빌드마다 GitHub의 main에서 받으므로 vars/를 고치면 push만 하면 된다.
import jenkins.plugins.git.GitSCMSource
import jenkins.plugins.git.traits.BranchDiscoveryTrait
import org.jenkinsci.plugins.workflow.libs.GlobalLibraries
import org.jenkinsci.plugins.workflow.libs.LibraryConfiguration
import org.jenkinsci.plugins.workflow.libs.SCMSourceRetriever

def source = new GitSCMSource('https://github.com/KCCI-DroneProject/Pi5-JenkinsServer.git')
source.traits = [new BranchDiscoveryTrait()]

def library = new LibraryConfiguration('kdrone', new SCMSourceRetriever(source))
library.defaultVersion = 'main'
library.implicit = false
library.allowVersionOverride = true
// 라이브러리 커밋이 각 저장소 빌드의 변경 목록에 섞이지 않게 한다.
library.includeInChangesets = false

// 화면에서 추가한 다른 라이브러리는 그대로 두고 kdrone만 바꾼다.
def libraries = GlobalLibraries.get()
libraries.libraries = libraries.libraries.findAll { it.name != 'kdrone' } + [library]
libraries.save()
