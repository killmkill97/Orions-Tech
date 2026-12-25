$ErrorActionPreference='Stop'
$res=Join-Path $PSScriptRoot '../neoforge-1.21.1/src/main/resources'
function W($p,$j){$p=Join-Path $res $p;New-Item -ItemType Directory -Force (Split-Path $p)|Out-Null;[IO.File]::WriteAllText($p,($j|ConvertTo-Json -Depth 25))}
$source=Get-Content (Join-Path $PSScriptRoot '../neoforge-1.21.1/src/main/java/dev/oriontech/neoforge/registry/ModMoltenMetals.java') -Raw
foreach($match in [regex]::Matches($source,'register\("([a-z0-9_]+)"')){
$metal=$match.Groups[1].Value;if($metal -in @('magmatter','q_ball','computronium','solder_alloy','stainless_steel','kanthal','lithium','titanium','nichrome','osmiridium','inconel_718','chromoly_steel','magnalium','nickel_aluminide','duralumin','titanium_palladium','aluminum_bronze','silumin','naval_brass','manganese_steel')){continue}
$ns=if($metal -in @('iron','gold','copper')){'minecraft'}else{'orionstech'}
W "data/orionstech/recipe/smelting/$($metal)_dust_to_ingot.json" @{type='orionstech:metal_dust_smelting';category='misc';ingredient=@{item="orionstech:$($metal)_dust"};result=@{id="$($ns):$($metal)_ingot";count=1};experience=0.0;cookingtime=200}
}
W 'data/orionstech/recipe/crafting/coal_dust_from_hammer.json' @{type='minecraft:crafting_shapeless';ingredients=@(@{item='minecraft:coal'},@{tag='orionstech:tools/hammer'});result=@{id='orionstech:coal_dust';count=1}}
