package com.techwadh.store

import android.content.Context
import com.techwadh.engine.*
import java.io.*
import java.util.concurrent.ArrayBlockingQueue

/** Versioned native render-state journal. Samples actual preview, not Android screen pixels.
 * Producer never blocks on disk. A full queue ends the take with an explicit error. */
object LiveCapture {
    private const val MAGIC=0x54575332
    private const val FPS=30
    private const val LIMIT=1024L*1024*1024
    private const val RESERVE=128L*1024*1024
    data class Sample(val index:Int,val frame:Any,val look:StudioLook,val variant:Int,val layers:TextLayers.ExportLayers,val gain:Float)
    data class Take(val file:File,val frames:Int,val scene:String=""){val seconds:Int get()=(frames+FPS-1)/FPS}
    data class State(val active:Boolean=false,val saving:Boolean=false,val frames:Int=0,val message:String="")
    @Volatile var state=State()
        private set
    @Volatile private var job:Job?=null
    @Volatile private var overlays:Pair<String,TextLayers.ExportLayers>?=null
    @Volatile private var gain=0.9f
    @Volatile private var enabled=true
    private class Job(val file:File,val scene:String){
        val queue=ArrayBlockingQueue<Sample>(24)
        @Volatile var accepting=true
        @Volatile var error:String?=null
        var firstNs=-1L;var lastIndex=-1
    }
    fun setLayers(scene:String,layers:TextLayers.ExportLayers){overlays=scene to layers}
    fun setGain(value:Float){gain=value.coerceIn(0f,1f)}
    fun setEnabled(value:Boolean){enabled=value}
    @Synchronized fun latest(ctx:Context):Take? {
        val prefs=ctx.getSharedPreferences("capture",Context.MODE_PRIVATE)
        val name=prefs.getString("file",null)?:return null
        if(!name.matches(Regex("take-[a-zA-Z0-9-]+[.]bin")))return null
        val f=File(ctx.filesDir,name);val n=prefs.getInt("frames",0)
        return if(f.isFile&&n>0)Take(f,n,prefs.getString("scene-"+name,"").orEmpty())else null
    }
    @Synchronized fun library(ctx:Context,scene:String):List<Take>{
        val prefs=ctx.getSharedPreferences("capture",Context.MODE_PRIVATE)
        val items=ctx.filesDir.listFiles()?.filter{it.isFile&&it.name.matches(Regex("take-[a-zA-Z0-9-]+[.]bin"))}?:emptyList()
        val last=latest(ctx)
        return items.mapNotNull{f->
            val n=prefs.getInt("frames-"+f.name,if(last?.file==f)last.frames else 0)
            val id=prefs.getString("scene-"+f.name,"").orEmpty()
            if(n>0&&(id==scene||id.isEmpty()))Take(f,n,id)else null
        }.sortedByDescending{it.file.lastModified()}
    }
    @Synchronized fun start(ctx:Context,scene:String=""){
        check(job==null){"A take is still being saved"}
        check(ctx.filesDir.usableSpace>RESERVE*2){"Not enough storage for recording"}
        val context=ctx.applicationContext;val f=File.createTempFile("capture-", ".part",context.filesDir);val j=Job(f,scene)
        job=j;state=State(active=true,message="Recording")
        Thread({write(context,j)},"StudioCapture").start()
    }
    @Synchronized fun stop(){
        val j=job?:return;j.accepting=false;state=state.copy(active=false,saving=true,message="Saving take")
    }
    @Synchronized fun offer(frame:Any,look:StudioLook,variant:Int,now:Long){
        val j=job?:return;if(!j.accepting)return
        if(j.firstNs<0)j.firstNs=now
        val index=((now-j.firstNs).coerceAtLeast(0)*FPS/1_000_000_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if(index<=j.lastIndex)return
        if(index>=FPS*3600){stop();return}
        val id=when(frame){is SquareFrame->"recursive-squares";is ParticleFrame->"multiplication-reactor";is CubeFrame->"cube-continuum";is RailFrame->"helix-railway";is FountainFrame->"marble-fountain";is FractalFrame->"fractal-studio";is StackFrame->"stack-smash";is DominoFrame->"domino-cascade";is CompressionFrame->"chromatic-compression";is OdysseyFrame->"scale-odyssey";is TerraFrame->"terra-roll";is SliceFrame->"slice-forge";else->return}
        val layer=overlays?.takeIf{it.first==id}?.second?:TextLayers.ExportLayers(emptyList(),1f)
        if(!j.queue.offer(Sample(index,frame,look,variant,layer,if(enabled)gain else 0f))){
            j.error="Recording stopped: storage writer could not keep up";stop();return
        }
        j.lastIndex=index;state=State(active=true,frames=index+1,message="Recording")
    }
    private fun write(ctx:Context,j:Job){
        var count=0;var samples=0;var limitReached=false
        var result=State(message="Capture failed")
        try{
            DataOutputStream(BufferedOutputStream(FileOutputStream(j.file),65536)).use{out->
                out.writeInt(MAGIC)
                while(j.accepting||j.queue.isNotEmpty()){
                    val s=j.queue.poll(100,java.util.concurrent.TimeUnit.MILLISECONDS)?:continue
                    writeSample(out,s);count=s.index+1;samples++
                    if(samples%15==0){out.flush();if(j.file.length()>LIMIT||ctx.filesDir.usableSpace<RESERVE){synchronized(this){j.accepting=false;j.queue.clear()};limitReached=true;break}}
                }
                out.writeInt(-1);out.flush()
            }
            check(count>0){"No frames captured"}
            check(j.error==null){j.error.orEmpty()}
            val previous=latest(ctx)
            val final=File(ctx.filesDir,"take-"+java.util.UUID.randomUUID()+".bin")
            check(j.file.renameTo(final)){"Cannot finalize take"}
            val edit=ctx.getSharedPreferences("capture",Context.MODE_PRIVATE).edit()
            if(previous!=null)edit.putInt("frames-"+previous.file.name,previous.frames).putString("scene-"+previous.file.name,previous.scene)
            val saved=edit.putString("file",final.name).putInt("frames",count).putInt("frames-"+final.name,count).putString("scene-"+final.name,j.scene).commit()
            if(!saved){final.delete();error("Cannot save take metadata")}
            // Saved takes are a non-destructive library. Never remove previous captures implicitly.
            result=State(frames=count,message=if(limitReached)"Take saved · storage safety limit" else "Take saved")
        }catch(e:Exception){result=State(message="Capture failed: "+(e.message?:e.javaClass.simpleName))}
        finally{j.file.delete();synchronized(this){if(job===j){job=null;state=result}}}
    }
    private fun writeSample(o:DataOutputStream,s:Sample){
        o.writeInt(s.index);o.writeInt(s.variant);o.writeFloat(s.gain)
        with(s.look){o.writeInt(background);o.writeInt(first);o.writeInt(second);o.writeInt(style);o.writeInt(backdrop)}
        when(val f=s.frame){
            is SquareFrame->{o.writeByte(1);o.writeInt(f.depth);o.writeFloat(f.fraction);o.writeInt(f.palette)}
            is ParticleFrame->{o.writeByte(2);o.writeInt(f.count);o.writeFloat(f.angle);o.writeInt(f.limit);o.writeLong(f.hits);o.writeInt(f.variant);for(x in f.packed)o.writeFloat(x)}
            is SliceFrame->{o.writeByte(if(f.expanded)23 else 22);f.write(o)}
            is TerraFrame->{if(f.continuous){o.writeByte(21);f.writeUltimate(o)}else if(f.stable){o.writeByte(20);f.writeUltimate(o)}else if(f.design.finalCourse){o.writeByte(19);f.writeUltimate(o)}else{o.writeByte(18);f.write(o)}}
            is OdysseyFrame->{o.writeByte(16);f.write(o)}
            is CompressionFrame->{o.writeByte(15);f.write(o)}
            is DominoFrame->{o.writeByte(if(f.version==2)14 else 13);o.writeInt(f.variant);o.writeInt(f.parameter);o.writeDouble(f.seconds);o.writeLong(f.impacts);o.writeInt(f.tone)}
            is StackFrame->{o.writeByte(if(f.geometry==2)12 else 11);o.writeInt(f.variant);o.writeInt(f.parameter);o.writeInt(f.level);o.writeInt(f.total);o.writeInt(f.cleared);o.writeInt(f.score);o.writeDouble(f.angle);o.writeDouble(f.depth);o.writeDouble(f.camera);o.writeDouble(f.velocity);o.writeDouble(f.charge);o.writeDouble(f.power);o.writeInt(f.status);o.writeBoolean(f.automatic);o.writeBoolean(f.smashing);o.writeDouble(f.time);o.writeDouble(f.bounceAge);o.writeInt(f.debris.size);for(x in f.debris)o.writeFloat(x);for(x in f.events)o.writeLong(x);o.writeDouble(f.waveDepth);if(f.geometry==2)for(x in f.rigid)o.writeFloat(x)}
            is FractalFrame->{o.writeByte(when(f.version){1->7;2->8;else->9});o.writeInt(f.variant);o.writeInt(f.rate);o.writeDouble(f.seconds)}
            is FountainFrame->{o.writeByte(if(f.mechanical)6 else 5);o.writeInt(f.variant);o.writeInt(f.heightIndex);o.writeInt(f.count);o.writeLong(f.impacts);o.writeFloat(f.apex);for(x in f.packed)o.writeFloat(x);if(f.mechanical){o.writeLong(f.launches);for(x in f.depth)o.writeFloat(x);for(x in f.levers)o.writeFloat(x)}}
            is RailFrame->{o.writeByte(4);o.writeInt(f.variant);o.writeInt(f.wagons);o.writeDouble(f.distance);o.writeDouble(f.velocity);o.writeLong(f.joints)}
            is CubeFrame->{o.writeByte(3);o.writeFloat(f.x);o.writeFloat(f.y);o.writeFloat(f.z);o.writeFloat(f.axisX);o.writeFloat(f.axisZ);o.writeFloat(f.degrees);o.writeInt(f.variant);o.writeLong(f.rolls);o.writeLong(f.fits);o.writeUTF(f.phase);o.writeInt(f.targetX);o.writeInt(f.targetZ);o.writeLong(f.stage);o.writeInt(f.trackW);o.writeInt(f.trackD);o.writeFloat(f.local);o.writeBoolean(f.classic)}
            else->error("Unknown scene frame")
        }
        o.writeFloat(s.layers.pixelsPerSpAt720);o.writeInt(s.layers.items.size)
        for(l in s.layers.items){o.writeUTF(l.id);o.writeUTF(l.text);o.writeInt(l.color);o.writeFloat(l.size);o.writeFloat(l.x);o.writeFloat(l.y)}
    }
    class Reader(file:File):Closeable{
        private val input=DataInputStream(BufferedInputStream(FileInputStream(file),65536))
        private var next:Sample?=null;private var current:Sample?=null;private var last=-1
        init{try{check(input.readInt()==MAGIC){"Unsupported capture format"};next=read()}catch(e:Exception){input.close();throw e}}
        private fun read():Sample?{
            val i=input.readInt();if(i==-1)return null;check(i>last);last=i
            val v=input.readInt();val gain=input.readFloat()
            val look=StudioLook(input.readInt(),input.readInt(),input.readInt(),input.readInt(),input.readInt())
            val frame=when(input.readUnsignedByte()){
                1->SquareFrame(input.readInt(),input.readFloat(),input.readInt())
                2->{val n=input.readInt();check(n in 0..ParticleReactor.CAPACITY);val a=input.readFloat();val l=input.readInt();val h=input.readLong();val p=input.readInt();ParticleFrame(n,a,l,h,FloatArray(n*3){input.readFloat()},p)}
                23->SliceFrame.readExpanded(input)
                22->SliceFrame.read(input)
                21->TerraFrame.readContinuous(input)
                20->TerraFrame.readStable(input)
                19->TerraFrame.readUltimate(input)
                18->TerraFrame.read(input)
                17->TerraFrame.read(input,false)
                16->OdysseyFrame.read(input)
                15->CompressionFrame.read(input)
                14->DominoFrame(input.readInt(),input.readInt(),input.readDouble(),input.readLong(),input.readInt(),2)
                13->DominoFrame(input.readInt(),input.readInt(),input.readDouble(),input.readLong(),input.readInt())
                12->{val v=input.readInt();val p=input.readInt();val l=input.readInt();val t=input.readInt();val c=input.readInt();val s=input.readInt();val a=input.readDouble();val d=input.readDouble();val cam=input.readDouble();val vel=input.readDouble();val charge=input.readDouble();val power=input.readDouble();val status=input.readInt();val auto=input.readBoolean();val smash=input.readBoolean();val time=input.readDouble();val bounce=input.readDouble();val n=input.readInt();check(n in 0..StackDesign.MAX_DEBRIS*7&&n%7==0);StackFrame(v,p,l,t,c,s,a,d,cam,vel,charge,power,status,auto,smash,time,bounce,FloatArray(n){input.readFloat()},LongArray(6){input.readLong()},input.readDouble(),FloatArray(n/7*10){input.readFloat()},2)}
                11->{val v=input.readInt();val p=input.readInt();val l=input.readInt();val t=input.readInt();val c=input.readInt();val s=input.readInt();val a=input.readDouble();val d=input.readDouble();val cam=input.readDouble();val vel=input.readDouble();val charge=input.readDouble();val power=input.readDouble();val status=input.readInt();val auto=input.readBoolean();val smash=input.readBoolean();val time=input.readDouble();val bounce=input.readDouble();val n=input.readInt();check(n in 0..StackDesign.MAX_DEBRIS*7&&n%7==0);StackFrame(v,p,l,t,c,s,a,d,cam,vel,charge,power,status,auto,smash,time,bounce,FloatArray(n){input.readFloat()},LongArray(6){input.readLong()},input.readDouble())}
                10->{val v=input.readInt();val p=input.readInt();val l=input.readInt();val t=input.readInt();val c=input.readInt();val s=input.readInt();val a=input.readDouble();val d=input.readDouble();val cam=input.readDouble();val vel=input.readDouble();val charge=input.readDouble();val power=input.readDouble();val status=input.readInt();val auto=input.readBoolean();val smash=input.readBoolean();val time=input.readDouble();val bounce=input.readDouble();val n=input.readInt();check(n in 0..StackDesign.MAX_DEBRIS*7&&n%7==0);StackFrame(v,p,l,t,c,s,a,d,cam,vel,charge,power,status,auto,smash,time,bounce,FloatArray(n){input.readFloat()},LongArray(6){input.readLong()})}
                9->FractalFrame(input.readInt(),input.readInt(),input.readDouble(),3)
                8->FractalFrame(input.readInt(),input.readInt(),input.readDouble(),2)
                7->FractalFrame(input.readInt(),input.readInt(),input.readDouble(),1)
                6->{val v=input.readInt();val h=input.readInt();val n=input.readInt();check(v in FountainDesign.rigs.indices&&n in 0..FountainDesign.CAPACITY);val hits=input.readLong();val apex=input.readFloat();val packed=FloatArray(n*3){input.readFloat()};val launches=input.readLong();val depth=FloatArray(n){input.readFloat()};val levers=FloatArray(FountainDesign.rigs[v].size*2){input.readFloat()};FountainFrame(v,h,n,hits,apex,packed,depth,levers,launches)}
                5->{val v=input.readInt();val h=input.readInt();val n=input.readInt();check(n in 0..FountainDesign.CAPACITY);val hits=input.readLong();val apex=input.readFloat();FountainFrame(v,h,n,hits,apex,FloatArray(n*3){input.readFloat()})}
                4->RailFrame(input.readInt(),input.readInt(),input.readDouble(),input.readDouble(),input.readLong())
                3->CubeFrame(input.readFloat(),input.readFloat(),input.readFloat(),input.readFloat(),input.readFloat(),input.readFloat(),input.readInt(),input.readLong(),input.readLong(),input.readUTF(),input.readInt(),input.readInt(),input.readLong(),input.readInt(),input.readInt(),input.readFloat(),input.readBoolean())
                else->error("Unknown capture scene")
            }
            val scale=input.readFloat();val n=input.readInt();check(n in 0..14)
            val layers=List(n){OverlayComposition.Item(input.readUTF(),input.readUTF(),input.readInt(),input.readFloat(),input.readFloat(),input.readFloat())}
            return Sample(i,frame,look,v,TextLayers.ExportLayers(layers,scale),gain)
        }
        fun at(index:Int):Sample{
            while(next!=null&&next!!.index<=index){current=next;next=read()}
            return checkNotNull(current){"Capture missing first frame"}
        }
        override fun close(){input.close()}
    }
}
