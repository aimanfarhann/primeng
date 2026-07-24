# One-command local dev for Windows PowerShell: infra + backend + frontend.
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

Write-Host "==> Starting infrastructure (PostgreSQL + MailHog)..."
docker compose up -d

Write-Host "==> Waiting for PostgreSQL to be healthy..."
do {
    Start-Sleep -Seconds 2
    $status = docker inspect -f '{{.State.Health.Status}}' sakai-postgres 2>$null
} until ($status -eq "healthy")
Write-Host "    PostgreSQL is ready."

Write-Host "==> Starting backend on http://localhost:8080 ..."
$backend = Start-Process -FilePath "cmd.exe" -ArgumentList "/c", "cd backend && mvnw.cmd spring-boot:run" -PassThru -NoNewWindow

Write-Host "==> Starting frontend on http://localhost:4200 ..."
$frontend = Start-Process -FilePath "cmd.exe" -ArgumentList "/c", "cd sakai-ng && npm start" -PassThru -NoNewWindow

Write-Host ""
Write-Host "==> Everything is starting up:"
Write-Host "      Storefront/Admin : http://localhost:4200"
Write-Host "      API              : http://localhost:8080"
Write-Host "      Swagger UI       : http://localhost:8080/swagger-ui.html"
Write-Host "      MailHog UI       : http://localhost:8025"
Write-Host "    Close this window or Ctrl+C to stop."

try {
    Wait-Process -Id $backend.Id, $frontend.Id
} finally {
    Stop-Process -Id $backend.Id, $frontend.Id -Force -ErrorAction SilentlyContinue
}
