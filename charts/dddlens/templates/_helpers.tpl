{{/* Name of the release's resources. */}}
{{- define "dddlens.fullname" -}}
{{- if contains .Chart.Name .Release.Name -}}
{{- .Release.Name | trunc 63 | trimSuffix "-" -}}
{{- else -}}
{{- printf "%s-%s" .Release.Name .Chart.Name | trunc 63 | trimSuffix "-" -}}
{{- end -}}
{{- end -}}

{{/* Labels of every resource. */}}
{{- define "dddlens.labels" -}}
app.kubernetes.io/name: {{ .Chart.Name }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
{{- end -}}

{{/* Labels that select the pods. */}}
{{- define "dddlens.selectorLabels" -}}
app.kubernetes.io/name: {{ .Chart.Name }}
app.kubernetes.io/instance: {{ .Release.Name }}
{{- end -}}

{{/* Name of the Secret with the credentials, empty without any. */}}
{{- define "dddlens.credentials" -}}
{{- if .Values.credentials.existingSecret -}}
{{- .Values.credentials.existingSecret -}}
{{- else if or .Values.credentials.gitCredentials .Values.credentials.mavenSettings -}}
{{- include "dddlens.fullname" . }}-credentials
{{- end -}}
{{- end -}}

{{/* Name of the Secret with the Maven settings: the one of maven, else the one of the credentials. */}}
{{- define "dddlens.mavenSettings" -}}
{{- if .Values.maven.settingsSecret -}}
{{- .Values.maven.settingsSecret -}}
{{- else -}}
{{- include "dddlens.credentials" . -}}
{{- end -}}
{{- end -}}

{{/* The settings of git, as GIT_CONFIG_KEY_n and GIT_CONFIG_VALUE_n, one "key=value" per line. */}}
{{- define "dddlens.gitConfig" -}}
{{- if include "dddlens.credentials" . }}
credential.helper=store --file=/etc/dddlens/credentials/git-credentials
{{- end }}
{{- if .Values.git.credentialsSecret }}
credential.helper=store --file=/etc/dddlens/git/git-credentials
{{- end }}
{{- if .Values.certificates.secret }}
http.sslCAInfo=/var/run/dddlens/ca/ca-bundle.crt
{{- end }}
{{- end -}}
