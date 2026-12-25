$ErrorActionPreference = 'Stop'
$tooling = Join-Path $PSScriptRoot '../neoforge-1.21.1/src/main/resources/data/orionstech/recipe/tooling'

# Adjacent gauge conversions already exist in OT and Grid Engineering.
# Generate only the shortcuts that fit in a 3x3 crafting grid.
function Write-WireCombinations([string]$wire) {
    $name = $wire.Split(':')[1]
    foreach ($from in 1, 2, 4) {
        $inputId = if ($from -eq 1) { $wire } else { "${wire}_${from}mm" }
        foreach ($count in 4, 8) {
            $to = $from * $count
            if ($to -gt 16) { continue }
            $recipe = [ordered]@{
                type = 'minecraft:crafting_shapeless'
                category = 'redstone'
                ingredients = @(@{ item = $inputId }) * $count
                result = [ordered]@{ id = "${wire}_${to}mm"; count = 1 }
            }
            $path = Join-Path $tooling "${name}_${from}mm_to_${to}mm.json"
            [IO.File]::WriteAllText($path, ($recipe | ConvertTo-Json -Depth 5) + "`n")
        }
    }
}

# Use the existing bare wire families, including superconductors.
foreach ($file in Get-ChildItem -LiteralPath $tooling -Filter '*_wire_1mm_to_2mm.json' -File) {
    $base = Get-Content -LiteralPath $file.FullName -Raw | ConvertFrom-Json
    $wire = $base.ingredients[0].item
    if ($wire -match '^orionstech:(?!coated_)[a-z_]+_wire$') {
        Write-WireCombinations $wire
    }
}

# Only the GE materials enabled by OrionTechNeoForge.isAllowedGridItem.
foreach ($metal in 'copper', 'tin', 'iron', 'nickel', 'gold', 'steel', 'electrum') {
    Write-WireCombinations "gridengineering:${metal}_wire"
}
