package dev.oriontech.neoforge.me;
import java.util.*;
public record MePatternSpec(List<MeBuffer.Stack> inputs,List<MeBuffer.Stack> outputs){public MePatternSpec{inputs=List.copyOf(inputs);outputs=List.copyOf(outputs);}}
