param(
    [string]$Grade = "",
    [string]$Subject = "",
    [switch]$Force,
    [switch]$AllStale
)

$ErrorActionPreference = 'Stop'
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Push-Location (Split-Path -Parent $scriptDir)

try {
    if ($AllStale) {
        node -e "
            const updater = require('./server/knowledge-updater');
            const helpers = require('./server/index');
            (async () => {
                const pairs = updater.getAllCurriculumPairs();
                let updated = 0;
                for (const p of pairs) {
                    const fresh = updater.getKnowledgeFreshness(p.gradeData, p.subjectData);
                    if (fresh.status === 'stale' || fresh.status === 'missing') {
                        console.log('Atualizando:', p.gradeName, '-', p.subjectName);
                        await updater.refreshSubjectKnowledge({ grade: p.gradeName, subject: p.subjectName, force: true, helpers });
                        updated++;
                    }
                }
                console.log('Concluído. Matérias atualizadas:', updated);
            })().catch(e => { console.error(e.message || e); process.exit(1); });
        "
        exit $LASTEXITCODE
    }

    if (-not $Grade -or -not $Subject) {
        Write-Host 'Uso:'
        Write-Host '  .\server\atualizar-conhecimento.ps1 -Grade "1ª série do Ensino Médio" -Subject "Biologia" [-Force]'
        Write-Host '  .\server\atualizar-conhecimento.ps1 -AllStale'
        exit 1
    }

    $forceFlag = if ($Force) { 'true' } else { 'false' }
    $env:TARGET_GRADE = $Grade
    $env:TARGET_SUBJECT = $Subject
    $env:TARGET_FORCE = $forceFlag
    node -e "
        const updater = require('./server/knowledge-updater');
        const helpers = require('./server/index');
        updater.refreshSubjectKnowledge({
            grade: process.env.TARGET_GRADE,
            subject: process.env.TARGET_SUBJECT,
            force: process.env.TARGET_FORCE === 'true',
            helpers
        }).then(res => {
            console.log(JSON.stringify(res, null, 2));
        }).catch(err => {
            console.error(err.message || err);
            process.exit(1);
        });
    "
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
