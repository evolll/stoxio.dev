#!/bin/sh

#
# Copyright (C) 2023-2026 RollW
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#        http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#

app_path=$0

while
  APP_HOME=${app_path%"${app_path##*/}"}
  [ -h "$app_path" ]
do
  ls=$(ls -ld "$app_path")
  link=${ls#*' -> '}
  case $link in
    /*) app_path=$link ;;
    *) app_path=$APP_HOME$link ;;
  esac
done

die() {
  echo
  echo "$*"
  echo
  exit 1
} >&2

cygwin=false
msys=false
case "$(uname)" in
  CYGWIN*) cygwin=true ;;
  MSYS* | MINGW*) msys=true ;;
esac

if [ -n "$JAVA_HOME" ]; then
  if [ -x "$JAVA_HOME/jre/sh/java" ]; then
    JAVACMD=$JAVA_HOME/jre/sh/java
  else
    JAVACMD=$JAVA_HOME/bin/java
  fi
  if [ ! -x "$JAVACMD" ]; then
    die "ERROR: JAVA_HOME is set to an invalid directory: $JAVA_HOME

Please set the JAVA_HOME variable in your environment to match the
location of your Java installation."
  fi
else
  JAVACMD=java
  if ! command -v java >/dev/null 2>&1; then
    die "ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.

Please set the JAVA_HOME variable in your environment to match the
location of your Java installation."
  fi
fi

if "$cygwin" || "$msys"; then
  JAVACMD=$(cygpath --unix "$JAVACMD")
  for arg; do
    if
      case $arg in
      -*) false ;;
      /?*)
        t=${arg#/}
        t=/${t%%/*}
        [ -e "$t" ]
        ;;
      *) false ;;
      esac
    then
      arg=$(cygpath --path --ignore --mixed "$arg")
    fi
    shift
    set -- "$@" "$arg"
  done
fi

cd "$APP_HOME.." || die "Cannot enter working directory."

STOXIO_JAR="./lib/stoxio.jar"

if [ ! -f "$STOXIO_JAR" ]; then
  die "Error: '$STOXIO_JAR' does not exist.
Please verify that this is a standard release package."
fi

DEFAULT_JVM_OPTS='"-Xmx512m" "-Xms64m"'

if ! command -v xargs >/dev/null 2>&1; then
  die "xargs is not available"
fi

JAVA_OPTS=$(
  printf '%s\n' "$DEFAULT_JVM_OPTS $JAVA_OPTS" |
    xargs -n1 |
    sed ' s~[^-[:alnum:]+,./:=@_]~\&~g; ' |
    tr '\n' ' '
)

exec "$JAVACMD" $JAVA_OPTS -jar "$STOXIO_JAR" "$@"
