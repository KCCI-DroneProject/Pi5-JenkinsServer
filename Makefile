.DEFAULT_GOAL := help
.PHONY: help up down update logs status password

help: ## 명령 목록
	@grep -E '^[a-z]+:.*##' $(MAKEFILE_LIST) | awk -F ':.*## ' '{printf "  make %-10s %s\n", $$1, $$2}'

up: ## 빌드하고 백그라운드 실행
	docker compose up -d --build

down: ## 중지 (설정과 빌드 기록은 남는다)
	docker compose down

update: ## git pull 받고 다시 빌드해서 재시작 (설정과 빌드 기록은 남는다)
	git pull --ff-only
	docker compose down
	docker compose up -d --build

logs: ## 로그 보기
	docker compose logs -f

status: ## 상태 보기
	docker compose ps

password: ## 처음 접속할 때 쓰는 비밀번호 보기
	docker compose exec jenkins cat /var/jenkins_home/secrets/initialAdminPassword
