package dev.oriontech.neoforge.recipeeditor;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Files in editor/ are author-owned. Existing recipes need a known source owner. */
final class RecipeSources {
    static final Gson JSON=new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    static final int LIMIT=65536;
    private static final Pattern NAME=Pattern.compile("[a-z0-9_][a-z0-9_-]{0,79}");
    private final Path root;
    private final Set<String> manual;

    RecipeSources(Path project) throws IOException {
        this(project,"");
    }

    RecipeSources(Path project, String type) throws IOException {
        var module=project.toRealPath();
        String folder=RecipeForm.sourceFolder(type);
        root=module.resolve("src/main/resources/data/orionstech").resolve(folder.isEmpty()?"recipe":"kmutliblock/recipes/"+folder).toRealPath();
        if (!root.startsWith(module)) throw new IOException("소스 폴더 경로를 확인하세요.");
        manual=switch(type) {
            case RecipeForm.LCR -> Set.of("alumina_dust","hydrated_alumina_dust","copper_zinc_alumina_catalyst","dimethyl_ether","rp_1",
                    "nitrous_oxide","industrial_ethanol","isobutene","zeolite_dust","etbe","high_octane_gasoline",
                    "cetane_boosted_diesel","lpg","styrene_butadiene_rubber","sulfuric_acid");
            case RecipeForm.TOWER -> Set.of("distilled_water","hv_naphtha","ev_crude_oil");
            case RecipeForm.VACUUM -> Set.of("liquid_oxygen","chromoly_steel_ingot","magnalium_ingot","nickel_aluminide_ingot",
                    "duralumin_ingot","titanium_palladium_ingot","aluminum_bronze_ingot","silumin_ingot","naval_brass_ingot","manganese_steel_ingot","inconel_718_ingot","titanium_ingot");
            case RecipeForm.TMC -> Set.of("activated_alumina_dust","tungsten","tungsten_steel","chromoly_steel","magnalium","nickel_aluminide",
                    "duralumin","titanium_palladium","aluminum_bronze","silumin","naval_brass","manganese_steel","inconel_718","kanthal","lead_tin_bismuth_alloy","magnesium_diboride","molybdenum_carbide","nichrome","solder_alloy","stainless_steel","vanadium_silicide");
            case RecipeForm.EBF -> Set.of("lead_tin_bismuth_alloy","molybdenum_carbide","vanadium_silicide","magnesium_diboride","inconel_718","chromoly_steel","magnalium","nickel_aluminide",
                    "duralumin","titanium_palladium","aluminum_bronze","silumin","naval_brass","manganese_steel",
                    "steel_from_coal","steel_from_coke","steel_from_oxygen","steel_block_from_oxygen","coke_from_coal_block");
            default -> Set.copyOf(Files.readAllLines(module.resolve("src/dev/manual-recipes.txt")));
        };
    }

    boolean editable(String id) throws IOException {
        return (manual.contains(id) || id.startsWith("editor/") && NAME.matcher(id.substring(7)).matches())
                && Files.isRegularFile(file(id));
    }

    record Document(String id,String source) {}

    private Path file(String id) throws IOException {
        if (!(manual.contains(id) || id.startsWith("editor/") && NAME.matcher(id.substring(7)).matches()))
            throw new IOException("자동 생성 또는 편집 대상이 아닌 레시피입니다.");
        var path=root.resolve(id+".json").normalize();
        if (!path.startsWith(root)) throw new IOException("잘못된 소스 경로");
        for (var p=path;p!=null && !p.equals(root);p=p.getParent()) {
            if (Files.isSymbolicLink(p) || Files.exists(p) && !p.toRealPath().equals(p))
                throw new IOException("연결된 경로에는 저장할 수 없습니다.");
        }
        return path;
    }

    Document load(String id) throws IOException {
        var path=file(id);
        if (Files.size(path)>LIMIT*4L) throw new IOException("편집 가능한 JSON 크기를 초과했습니다.");
        String source=Files.readString(path);
        if (source.length()>LIMIT) throw new IOException("편집 가능한 JSON 크기를 초과했습니다.");
        return new Document(id,source);
    }

    List<String> list(String type) throws IOException {
        var ids=new TreeSet<>(manual);
        var folder=root.resolve("editor");
        if (Files.isDirectory(folder) && folder.toRealPath().equals(folder)) {
            try (var files=Files.newDirectoryStream(folder,"*.json")) {
                for (var p:files) {
                    String name=p.getFileName().toString();
                    String stem=name.substring(0,name.length()-5);
                    if (NAME.matcher(stem).matches()) ids.add("editor/"+stem);
                }
            }
        }
        var matches=new ArrayList<String>();
        for (String id:ids) {
            var path=file(id);
            if (!Files.isRegularFile(path)) continue;
            var json=JsonParser.parseString(load(id).source()).getAsJsonObject();
            if (type.equals(RecipeForm.typeOf(json))) matches.add(id);
        }
        return matches;
    }

    void delete(Document original) throws IOException {
        if(!load(original.id()).source().equals(original.source())) throw new IOException("원본이 변경되었습니다. 다시 불러오세요.");
        Files.delete(file(original.id()));
    }

    Document save(String name,Document original,String contents,String defaultName) throws IOException {
        if(original!=null || !name.isBlank()) return save(name,original,contents);
        String base=defaultName.replaceAll("[^a-z0-9_-]","_");
        if(base.isEmpty()) throw new IOException("결과 이름을 확인하세요.");
        base=base.substring(0,Math.min(65,base.length()));
        if(base.startsWith("-")||base.matches("con|prn|aux|nul|com[1-9]|lpt[1-9]"))base="_"+base;
        for(int n=1;;n++){
            try { return save(n==1?base:base+"_"+n,null,contents); }
            catch(FileAlreadyExistsException collision){ /* Try the next available recipe ID. */ }
        }
    }

    Document save(String name,Document original,String contents) throws IOException {
        if (contents.length()>LIMIT) throw new IOException("JSON 크기 초과");
        if (original==null && !NAME.matcher(name).matches())
            throw new IOException("파일 이름은 1~80자의 소문자·숫자·밑줄·붙임표로 입력하세요.");
        String id=original==null?"editor/"+name:original.id();
        var path=file(id);
        Files.createDirectories(path.getParent());
        var tmp=Files.createTempFile(path.getParent(),".recipe-", ".tmp");
        try {
            Files.writeString(tmp,contents);
            if (original==null) {
                // Without REPLACE_EXISTING a colliding new ID cannot overwrite a recipe.
                Files.move(tmp,path);
            } else {
                if (!original.source().equals(load(id).source())) throw new IOException("원본이 변경되었습니다. 다시 불러오세요.");
                Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(tmp); }
        return new Document(id,contents);
    }
}

