package dev.oriontech.neoforge.validation;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayDeque;
import net.minecraft.core.SectionPos;

/** World-independent, incrementally compiled cover for repeated large templates with the same alignment. */
final class SectionCover {
    final LongArrayList keys=new LongArrayList();
    final ArrayDeque<Bounds> pending=new ArrayDeque<>();
    final int ax,ay,az;
    SectionCover(Bounds local,int ax,int ay,int az) {
        this.ax=ax; this.ay=ay; this.az=az;
        Bounds b=local.move(ax,ay,az);
        pending.push(new Bounds(b.x0()>>4,b.y0()>>4,b.z0()>>4,b.x1()>>4,b.y1()>>4,b.z1()>>4));
    }
    void compileOne(ValidationPlan plan) {
        Bounds b=pending.pop();
        int x=b.x0(),y=b.y0(),z=b.z0();
        int dx=b.x1()-x,dy=b.y1()-y,dz=b.z1()-z;
        int lx=(x<<4)-ax,ly=(y<<4)-ay,lz=(z<<4)-az;
        Bounds local=new Bounds(lx,ly,lz,(b.x1()<<4)+15-ax,(b.y1()<<4)+15-ay,(b.z1()<<4)+15-az);
        boolean touches=false;
        for(var layer:plan.layers) if(layer.rule()!=null && layer.shape().mayTouch(local)) {touches=true;break;}
        if(!touches) return;
        if(dx==0 && dy==0 && dz==0) {
            for(int row=0;row<256;row++) if(plan.row(lx,ly+(row>>4),lz+(row&15))!=0) {
                keys.add(SectionPos.asLong(x,y,z));
                break;
            }
        } else split(pending,b);
    }

    static void split(ArrayDeque<Bounds> pending,Bounds b) {
        int x=b.x0(),y=b.y0(),z=b.z0(),mx=b.x1(),my=b.y1(),mz=b.z1();
        int dx=mx-x,dy=my-y,dz=mz-z,nx=x,ny=y,nz=z;
        if(dx>=dy && dx>=dz) { mx=x+dx/2; nx=mx+1; }
        else if(dy>=dz) { my=y+dy/2; ny=my+1; }
        else { mz=z+dz/2; nz=mz+1; }
        pending.push(new Bounds(nx,ny,nz,b.x1(),b.y1(),b.z1()));
        pending.push(new Bounds(x,y,z,mx,my,mz));
    }
}
