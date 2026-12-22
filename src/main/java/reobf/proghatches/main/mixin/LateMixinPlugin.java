package reobf.proghatches.main.mixin;

import java.util.List;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.FMLLaunchHandler;
import reobf.proghatches.main.MyMod;
import reobf.proghatches.main.asm.MirrorClassTransformer;

@LateMixin
public class LateMixinPlugin implements ILateMixinLoader {

    @Override
    public String getMixinConfig() {
        System.out.println("aaaaaaaaaaa");
        return "mixins.programmablehatches.late.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        System.out.println("aaaaaaaaaaa");

        // if(mixinClassName.equals("reobf.proghatches.main.mixin.mixins.part2.MixinProcessLogicDoNotCache")){

       /* String str = (Loader.instance()
            .getIndexedModList()
            .get("galacticgreg")
            .getVersion());

        System.out.println(str);

        String v1 = str.split("\\.")[2];
        String v2 = str.split("\\.")[3];
        System.out.println(v1);
        System.out.println(v2);
        if (Integer.valueOf(v1) >= 51) {
            if (v2.contains("-")) {
                v2 = v2.substring(0, v2.lastIndexOf("-"));
            }
            if (Integer.valueOf(v2) >= 69) {
                MixinPlugin.retLate.add("part2.MixinProcessLogicDoNotCache");
                MyMod.newGTCache = true;
            }
        }

        // }*/
        
        
        MixinPlugin.retLate.add("part2.MixinProcessLogicDoNotCache");
        MyMod.newGTCache = true;
        if (FMLLaunchHandler.side().isClient() && loadedMods.contains("guidenh"))
            MixinPlugin.retLate.add("part2.MixinGuideTooltipWidth");
        if (FMLLaunchHandler.side().isClient() && MixinPlugin.patternEncodingMixin
            && loadedMods.contains("gtneverreset"))
            MixinPlugin.retLate.add("MixinGTNRQuickTerminalTransfer");
        // Mixin has its final place in the transformer chain by now and no mod class has loaded yet: the
        // capture transformer goes after Mixin and sees GT's pattern target key as the JVM will define it.
        MirrorClassTransformer.registerCapture();
        MixinPlugin.retLate.add("MixinMirrorPatternTargetKey");
        return MixinPlugin.retLate;
    }

}
