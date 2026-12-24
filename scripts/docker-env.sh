# Sourced by the other scripts. Docker asks a credential helper before every pull, even for public images, and on
# macOS that helper can hang forever, which makes builds hang too. If it does not answer within 5 seconds, this run
# uses a separate Docker config without it. All images here are public, so no login is needed. ~/.docker is not changed.
if [ -z "${DOCKER_CONFIG:-}" ] && [ -f "$HOME/.docker/config.json" ] && command -v perl >/dev/null; then
  helper=$(sed -n 's/.*"credsStore"[^"]*"\([^"]*\)".*/\1/p' "$HOME/.docker/config.json")
  if [ -n "$helper" ] && command -v "docker-credential-$helper" >/dev/null; then
    # The helper is a Go program, and those ignore SIGALRM, so the timer lives in a parent that stops its own child.
    if ! echo https://index.docker.io/v1/ | perl -e '
        my $pid = fork; if (!$pid) { exec @ARGV or exit 1 }
        $SIG{ALRM} = sub { kill 9, $pid; waitpid $pid, 0; exit 1 };
        alarm 5; waitpid $pid, 0; exit 0;' "docker-credential-$helper" get >/dev/null 2>&1; then
      echo "Docker's credential helper ($helper) is not responding. Using public images without it for this run."
      DOCKER_HOST=${DOCKER_HOST:-$(docker context inspect --format '{{.Endpoints.docker.Host}}')}
      mkdir -p .docker-anonymous
      printf '{"cliPluginsExtraDirs":["%s/.docker/cli-plugins"]}\n' "$HOME" > .docker-anonymous/config.json
      DOCKER_CONFIG=$PWD/.docker-anonymous
      export DOCKER_HOST DOCKER_CONFIG
    fi
  fi
fi
