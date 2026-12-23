#!/bin/zsh
set -eu
cd "${0:A:h}"
service=${1:-}
users=${2:-}
current_year=$(TZ=Europe/Lisbon date +%Y)
year=${3:-$current_year}
interval=${WORKLOAD_SYNC_INTERVAL:-0}

if (( $# > 3 )) || [[ $service != (all|jira|gitlab) || $interval != <-> || $year != [1-9][0-9][0-9][0-9] ]] || (( year > current_year )); then
  print -u2 'Uso: ./sync.zsh all|jira|gitlab [user1,user2] [ano atual ou anterior]'
  exit 1
fi

if [[ $service != gitlab ]]; then
  [[ -n ${JIRA_EMAIL:-} ]] || read -r 'JIRA_EMAIL?Email da tua conta Jira: '
  [[ -n ${JIRA_CLOUD_ID:-} ]] || read -r 'JIRA_CLOUD_ID?Cloud ID: '
  if [[ -z ${JIRA_TOKEN:-} ]]; then
    read -rs 'JIRA_TOKEN?Token do Jira: '
    print
  fi
  : "${JIRA_TOKEN:?Falta o token do Jira}"
fi
if [[ $service != jira ]]; then
  if [[ -z ${GITLAB_TOKEN:-} ]]; then
    read -rs 'GITLAB_TOKEN?Token do GitLab: '
    print
  fi
  : "${GITLAB_TOKEN:?Falta o token do GitLab}"
fi

run_workload_sync() (
  local source_name=$1 test_class=$2
  if [[ $source_name == jira ]]; then
    unset GITLAB_TOKEN
    export JIRA_EMAIL JIRA_CLOUD_ID JIRA_TOKEN
  else
    unset JIRA_TOKEN JIRA_EMAIL JIRA_CLOUD_ID
    export GITLAB_TOKEN
  fi
  print "Sincronização de $year · $source_name"
  mvn test "-Dtest=$test_class" "-Dworkload.poc=$source_name" "-Dworkload.users=$users" "-Dworkload.year=$year"
)

while true; do
  failed=()
  if [[ $service != gitlab ]]; then
    run_workload_sync jira JiraIntegrationTest || failed+=(Jira)
  fi
  if [[ $service != jira ]]; then
    run_workload_sync gitlab GitLabIntegrationTest || failed+=(GitLab)
  fi
  if (( ${#failed} )); then
    print -u2 "Falha na sincronização de ${(j:, :)failed}."
    exit 1
  fi
  (( interval > 0 )) || break
  print "Próxima sincronização dentro de $interval segundos. Usa Ctrl+C para terminar."
  sleep "$interval"
done
