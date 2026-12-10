PUML ?= plantuml/plantuml:1.2026.10
REDOCLY ?= @redocly/cli@1.25.0
ASYNCAPI ?= @asyncapi/cli@3.2.0
MKDOCS ?= mkdocs
NPM_CACHE ?= $(CURDIR)/.cache/npm

.PHONY: help diagrams diagrams-check contracts docs-build docs-serve check

help:
	@printf '%s\n' \
		'Общие команды:' \
		'  make diagrams        перерисовать SVG из .puml' \
		'  make diagrams-check  проверить, что SVG соответствуют .puml' \
		'  make contracts       проверить OpenAPI и AsyncAPI' \
		'  make docs-build      собрать сайт MkDocs в site/' \
		'  make docs-serve      локальный сервер http://127.0.0.1:8000' \
		'  make check           контракты + SVG + сборка сайта'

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

check: contracts diagrams-check docs-build
