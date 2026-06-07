.DEFAULT_GOAL := help
DC = docker compose
APP = $(DC) exec app

## —— Docker ————————————————————————————————————————
up: ## Start containers
	$(DC) up -d

down: ## Stop containers
	$(DC) down

build: ## Build/rebuild containers
	$(DC) build

## —— App ————————————————————————————————————————————
install: up ## Install dependencies
	$(APP) composer install

migrate: ## Run pending migrations
	$(APP) php bin/console doctrine:migrations:migrate --no-interaction

migration: ## Generate migration from entity diff
	$(APP) php bin/console doctrine:migrations:diff

cache-clear: ## Clear Symfony cache
	$(APP) php bin/console cache:clear

create-user: ## Create user — usage: make create-user EMAIL=x NAME="y" PASS=z ADMIN=1
	$(APP) php bin/console app:create-user \
		--email=$(EMAIL) --name="$(NAME)" --password=$(PASS) \
		$(if $(ADMIN),--admin,)

## —— Assets ———————————————————————————————————————
tailwind: ## Watch and recompile Tailwind
	$(APP) php bin/console tailwind:build --watch

tailwind-build: ## Compile Tailwind for production
	$(APP) php bin/console tailwind:build --minify

## —— Dev ——————————————————————————————————————————
shell: ## Shell into app container
	$(APP) bash

logs: ## Tail app logs
	$(DC) logs -f app

## —— First setup ———————————————————————————————————
setup: build install migrate create-admin ## Full first-time setup (set EMAIL NAME PASS)

.PHONY: help up down build install migrate migration cache-clear create-user tailwind tailwind-build shell logs setup

help:
	@grep -E '(^[a-zA-Z_-]+:.*?## .*)|(^## )' $(MAKEFILE_LIST) | \
		awk 'BEGIN {FS = ":.*?## "}; /^## / {print "\n\033[33m"$$0"\033[0m"} /^[^#]/ {printf "\033[32m%-25s\033[0m %s\n", $$1, $$2}'
