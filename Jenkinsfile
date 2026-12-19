pipeline {
  agent any

  environment {
    MAVEN_OPTS = '-Xmx1024m'
    PGHOST = '127.0.0.1'
    PGPORT = '5432'
  }

  options {
    buildDiscarder(logRotator(numToKeepStr: '15'))
    disableConcurrentBuilds()
    skipDefaultCheckout()
    timestamps()
    timeout(time: 20, unit: 'MINUTES')
  }

  stages {
    stage('Checkout and toolchain') {
      steps {
        checkout scm
        sh '''
          set -eu
          if [ -x /opt/jdks/jdk-27/bin/java ]; then
            export JAVA_HOME=/opt/jdks/jdk-27
            export PATH="$JAVA_HOME/bin:$PATH"
          elif [ -x /usr/lib/jvm/java-27-openjdk/bin/java ]; then
            export JAVA_HOME=/usr/lib/jvm/java-27-openjdk
            export PATH="$JAVA_HOME/bin:$PATH"
          fi

          java_major=$(java -version 2>&1 | sed -n 's/.*version "\\([0-9][0-9]*\\).*/\\1/p' | head -n 1)
          if [ "${java_major:-0}" -ne 27 ]; then
            echo "Java 27 obrigatorio em /opt/jdks/jdk-27, /usr/lib/jvm/java-27-openjdk ou PATH (encontrado: ${java_major:-desconhecido})" >&2
            exit 1
          fi

          java -version
          git rev-parse HEAD
          chmod +x ./mvnw
        '''
      }
    }

    stage('Secret hygiene check') {
      steps {
        sh '''
          set -eu
          if find . -maxdepth 4 -type f \\( -name 'openapi*.yaml' -o -name 'openapi*.yml' -o -name 'openapi*.json' \\) ! -path './target/*' | grep -q .; then
            echo "Snapshot OpenAPI estatico nao e permitido no repositorio." >&2
            exit 1
          fi

          if grep -RInE "(-----BEGIN [A-Z ]*PRIVATE KEY-----|AI_API_KEY=[A-Za-z0-9_\\-]{8,}|DB_PASSWORD=(?!CHANGE_ME|\\$\\{)[^\\s]{6,})" \
            --exclude-dir=.git --exclude-dir=target --exclude=.env.example .; then
            echo "Possivel segredo hardcoded detectado no repositorio!" >&2
            exit 1
          fi
        '''
      }
    }

    stage('Build and verify with ephemeral PostgreSQL') {
      steps {
        withCredentials([
          usernamePassword(
            credentialsId: 'teamgrando-ci-pg-admin',
            usernameVariable: 'PG_ADMIN_USER',
            passwordVariable: 'PG_ADMIN_PASSWORD'
          )
        ]) {
          sh '''
            set -eu
            if [ -x /opt/jdks/jdk-27/bin/java ]; then
              export JAVA_HOME=/opt/jdks/jdk-27
              export PATH="$JAVA_HOME/bin:$PATH"
            elif [ -x /usr/lib/jvm/java-27-openjdk/bin/java ]; then
              export JAVA_HOME=/usr/lib/jvm/java-27-openjdk
              export PATH="$JAVA_HOME/bin:$PATH"
            fi

            case "${BUILD_NUMBER:-}" in
              ''|*[!0-9]*) echo 'BUILD_NUMBER must be numeric' >&2; exit 1 ;;
            esac

            db_name="tg_ci_${BUILD_NUMBER}"
            migrator_role="tg_ci_mig_${BUILD_NUMBER}"
            app_role="tg_ci_app_${BUILD_NUMBER}"
            migrator_pass="$(openssl rand -hex 24)"
            app_pass="$(openssl rand -hex 24)"

            cleanup_db() {
              PGPASSWORD="$PG_ADMIN_PASSWORD" psql -h "$PGHOST" -p "$PGPORT" -U "$PG_ADMIN_USER" -d postgres -v ON_ERROR_STOP=0 <<SQL >/dev/null 2>&1 || true
SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '${db_name}' AND pid <> pg_backend_pid();
DROP DATABASE IF EXISTS ${db_name};
DROP ROLE IF EXISTS ${app_role};
DROP ROLE IF EXISTS ${migrator_role};
SQL
            }
            trap cleanup_db EXIT

            PGPASSWORD="$PG_ADMIN_PASSWORD" psql -h "$PGHOST" -p "$PGPORT" -U "$PG_ADMIN_USER" -d postgres -v ON_ERROR_STOP=1 <<SQL
CREATE ROLE ${migrator_role} LOGIN PASSWORD '${migrator_pass}' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE ROLE ${app_role} LOGIN PASSWORD '${app_pass}' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE DATABASE ${db_name} OWNER ${migrator_role} ENCODING 'UTF8';
SQL

            PGPASSWORD="$PG_ADMIN_PASSWORD" psql -h "$PGHOST" -p "$PGPORT" -U "$PG_ADMIN_USER" -d "${db_name}" -v ON_ERROR_STOP=1 <<SQL
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON DATABASE ${db_name} FROM PUBLIC;
GRANT CONNECT ON DATABASE ${db_name} TO ${migrator_role}, ${app_role};
ALTER SCHEMA public OWNER TO ${migrator_role};
GRANT USAGE, CREATE ON SCHEMA public TO ${migrator_role};
GRANT USAGE ON SCHEMA public TO ${app_role};
ALTER DEFAULT PRIVILEGES FOR ROLE ${migrator_role} IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${app_role};
ALTER DEFAULT PRIVILEGES FOR ROLE ${migrator_role} IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO ${app_role};
SQL

            export TEST_DB_URL="jdbc:postgresql://${PGHOST}:${PGPORT}/${db_name}"
            export TEST_DB_USER="${app_role}"
            export TEST_DB_PASSWORD="${app_pass}"
            export TEST_MIGRATION_DB_USER="${migrator_role}"
            export TEST_MIGRATION_DB_PASSWORD="${migrator_pass}"

            ./mvnw -B -ntp clean verify
          '''
        }
      }
      post {
        always {
          junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml,target/failsafe-reports/*.xml'
        }
      }
    }

    stage('SCA dependency check') {
      when {
        expression { env.ENABLE_OWASP_SCA == 'true' }
      }
      steps {
        withCredentials([string(credentialsId: 'teamgrando-nvd-api-key', variable: 'NVD_API_KEY')]) {
          sh '''
            set -eu
            if [ -x /opt/jdks/jdk-27/bin/java ]; then
              export JAVA_HOME=/opt/jdks/jdk-27
              export PATH="$JAVA_HOME/bin:$PATH"
            elif [ -x /usr/lib/jvm/java-27-openjdk/bin/java ]; then
              export JAVA_HOME=/usr/lib/jvm/java-27-openjdk
              export PATH="$JAVA_HOME/bin:$PATH"
            fi
            ./mvnw -B -ntp -Psca -DnvdApiKey="$NVD_API_KEY" org.owasp:dependency-check-maven:check
          '''
        }
      }
    }

    stage('Package checksum and manifest') {
      steps {
        sh '''
          set -eu
          jar=$(ls target/teamgrando-backend-*.jar | grep -v 'original' | head -n 1)
          test -n "$jar"
          test -f "$jar"
          sha256sum "$jar" > "${jar}.sha256"
          cat > target/build-manifest.txt <<MANIFEST
artifact=$(basename "$jar")
commit=$(git rev-parse HEAD)
build_number=${BUILD_NUMBER:-local}
built_at_utc=$(date -u +%Y-%m-%dT%H:%M:%SZ)
MANIFEST
        '''
      }
    }
  }

  post {
    always {
      archiveArtifacts allowEmptyArchive: true, artifacts: 'target/teamgrando-backend-*.jar,target/teamgrando-backend-*.jar.sha256,target/build-manifest.txt,target/classes/META-INF/sbom/application.cdx.json,target/site/jacoco/**,target/dependency-check-report.*'
    }
  }
}
