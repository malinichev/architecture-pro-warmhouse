PUML ?= plantuml/plantuml:1.2026.10
REDOCLY ?= @redocly/cli@1.25.0
ASYNCAPI ?= @asyncapi/cli@3.2.0
MKDOCS ?= mkdocs
NPM_CACHE ?= $(CURDIR)/.cache/npm

.PHONY: help answers answers-check diagrams diagrams-check contracts docs-build docs-serve services-test check

help:
	@printf '%s\n' \
		'Общие команды:' \
		'  make answers         синхронизировать Project_template с README.md' \
		'  make answers-check   проверить, что ответы в двух файлах совпадают' \
		'  make diagrams        перерисовать SVG из .puml' \
		'  make diagrams-check  проверить, что SVG соответствуют .puml' \
		'  make contracts       проверить OpenAPI и AsyncAPI' \
		'  make docs-build      собрать сайт MkDocs в site/' \
		'  make docs-serve      локальный сервер http://127.0.0.1:8000' \
		'  make services-test   тесты device-service, telemetry-service и монолита' \
		'  make check           контракты + SVG + сборка сайта'

answers:
	cp README.md Project_template

answers-check:
	@diff -q README.md Project_template >/dev/null && echo 'Project_template синхронизирован с README.md' || (echo 'Project_template расходится с README.md: выполните make answers'; exit 1)

diagrams:
	docker run --rm -v "$(CURDIR)/docs/c4":/work $(PUML) -tsvg -charset UTF-8 /work/*.puml
	docker run --rm -v "$(CURDIR)/docs/er":/work $(PUML) -tsvg -charset UTF-8 /work/*.puml

diagrams-check:
	@tmp=$$(mktemp -d) && trap 'rm -rf "$$tmp"' EXIT && \
	cp -R docs/c4 "$$tmp/c4" && cp -R docs/er "$$tmp/er" && \
	docker run --rm -v "$$tmp/c4":/work $(PUML) -tsvg -charset UTF-8 /work/*.puml && \
	docker run --rm -v "$$tmp/er":/work $(PUML) -tsvg -charset UTF-8 /work/*.puml && \
	diff -r docs/c4 "$$tmp/c4" && diff -r docs/er "$$tmp/er" && \
	echo 'SVG соответствуют .puml'

contracts:
	NPM_CONFIG_CACHE=$(NPM_CACHE) npx --yes $(REDOCLY) lint docs/api/openapi.yaml
	NPM_CONFIG_CACHE=$(NPM_CACHE) npx --yes $(ASYNCAPI) validate docs/api/asyncapi.yaml

docs-build:
	$(MKDOCS) build --strict

docs-serve:
	$(MKDOCS) serve

services-test:
	cd apps/device-service && ./run-tests.sh
	cd apps/telemetry-service && ./run-tests.sh
	cd apps/smart_home && \
		GOCACHE=$(CURDIR)/.cache/go-build \
		GOMODCACHE=$(CURDIR)/.cache/gomod \
		go test ./...

check: answers-check contracts diagrams-check docs-build
