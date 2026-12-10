package dev.wrench.island.gui;

import dev.wrench.island.IslandMod;
import dev.wrench.island.module.*;
import dev.wrench.island.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.Window;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** Five-column frosted-glass Wrench Client panel with scalable smooth TTF typography. */
public final class PanelScreen extends Screen {
    private static final float DESIGN_W=1020f, DESIGN_H=600f, LINE=15f, HEAD=38f, PAD=12f;
    private static final int TEXT=0xFFF3F5FA, DIM=0xFFA9B0C0, ACCENT=0xFF6EA8FF;
    private static final int K_MODULE=0,K_SETTING=1,K_FONT=2,K_LANG=3,K_SWITCH=4,K_HELP=5,K_POWER=6,K_FONTITEM=7;

    private enum Cat {
        COMBAT("Combat","Бой"), MOVE("Movement","Движение"), RENDER("Visuals","Визуализация"),
        PLAYER("Player","Игрок"), UTILITY("Utility","Утилиты");
        final String en,ru; Cat(String en,String ru){this.en=en;this.ru=ru;}
    }
    private record Hit(int x0,int y0,int x1,int y1,int kind,Module module,Setting setting,int index) {
        boolean in(int x,int y){return x>=x0&&x<x1&&y>=y0&&y<y1;}
    }
    private record Row(Setting setting,int y,int h,List<String> lines,String value){}
    private record Card(Module module,int col,int y,int h,List<Row> rows){}

    private final List<Hit> hits=new ArrayList<>(), topHits=new ArrayList<>();
    private final float[] scroll=new float[5], scrollTo=new float[5], maxScroll=new float[5];
    private final int[] colX=new int[5];
    private TextRenderer tr;
    private int fi,mx,my,fbW,fbH,colW,viewTop,viewBottom;
    private double guiScale=1.0;
    private float U=1f, lastPower=IslandMod.power?1f:0f, openProgress, helpAlpha;
    private long lastNs;
    private boolean lastL,lastR,lastTab,fontOpen;
    private boolean switchRequested;
    private NumSetting dragging;
    private int dragX0,dragX1;
    private Module helpTarget;

    public PanelScreen(){super(Text.empty());}
    @Override public boolean shouldPause(){return false;}

    private int s(float v){return Math.round(v*U);}
    private static Cat catOf(Module m){
        if(m instanceof KillAura||m instanceof TriggerBot||m instanceof AimAssist||m instanceof Velocity)return Cat.COMBAT;
        if(m instanceof Freecam||m instanceof Sprint||m instanceof NoSlow||m instanceof SafeWalk||m instanceof Step||m instanceof AutoClutch)return Cat.MOVE;
        if(m instanceof Arrows||m.name.equalsIgnoreCase("XRay"))return Cat.RENDER;
        if(m instanceof AutoTool||m instanceof FastPlace)return Cat.PLAYER;
        return Cat.UTILITY;
    }
    private String shown(Module m){
        if(m instanceof KillAura)return "KillAura";
        if(m instanceof TriggerBot)return "TriggerBot";
        if(m instanceof AimAssist)return "Aim Assist";
        if(m instanceof Velocity)return "Velocity";
        if(m instanceof Freecam)return "Freecam";
        if(m instanceof Sprint)return "Sprint";
        if(m instanceof NoSlow)return "No Slow";
        if(m instanceof SafeWalk)return "Safe Walk";
        if(m instanceof Step)return "Step";
        if(m instanceof AutoClutch)return "Auto Clutch";
        if(m instanceof AutoTool)return "Auto Tool";
        if(m instanceof FastPlace)return "Fast Place";
        if(m instanceof AntiAfk)return "Anti AFK";
        if(m instanceof Arrows)return "Projectile Preview";
        if(m.name.equalsIgnoreCase("XRay"))return "XRay";
        return m.name;
    }
    private String help(Module m){
        if(m instanceof KillAura)return UiFont.en?"Selects and attacks a target automatically. Cheat: yes — combat automation.":"Автоматически выбирает цель и атакует её. Чит-функция: да — автоматизация боя.";
        if(m instanceof TriggerBot)return UiFont.en?"Attacks when your crosshair is on a target. Cheat: yes — attack automation.":"Атакует цель, когда прицел наведён на неё. Чит-функция: да — автоматизация атаки.";
        if(m instanceof AimAssist)return UiFont.en?"Helps aim at a selected target. Cheat: yes — combat advantage.":"Помогает наводить прицел на выбранную цель. Чит-функция: да — преимущество в бою.";
        if(m instanceof Velocity)return UiFont.en?"Adjusts incoming knockback. Cheat: yes — changes combat mechanics.":"Настраивает получаемое отбрасывание. Чит-функция: да — меняет механику боя.";
        if(m instanceof Freecam)return UiFont.en?"Moves the camera independently from your player. Cheat: yes — extra view.":"Позволяет осматривать мир отдельно от персонажа. Чит-функция: да — дополнительный обзор.";
        if(m instanceof Sprint)return UiFont.en?"Keeps sprinting under selected conditions. Server rules may vary.":"Автоматически поддерживает бег при заданных условиях. Статус зависит от правил сервера.";
        if(m instanceof NoSlow)return UiFont.en?"Reduces slowdown from item use. Cheat: yes on most servers.":"Уменьшает замедление от использования предметов. Чит-функция: обычно да.";
        if(m instanceof SafeWalk)return UiFont.en?"Helps prevent walking off block edges. Server rules may vary.":"Помогает не сойти с края блока. Статус зависит от правил сервера.";
        if(m instanceof Step)return UiFont.en?"Changes how high you can step. Cheat: yes — movement change.":"Меняет высоту шага. Чит-функция: да — изменение движения.";
        if(m instanceof AutoClutch)return UiFont.en?"Tries to place a block while falling. Cheat: yes — automates an action.":"Пытается поставить блок во время падения. Чит-функция: да — автоматизирует действие.";
        if(m instanceof AutoTool)return UiFont.en?"Selects a suitable tool or weapon. Server rules may vary.":"Выбирает подходящий инструмент или оружие. Статус зависит от правил сервера.";
        if(m instanceof FastPlace)return UiFont.en?"Reduces the delay between item uses. Server rules may vary.":"Уменьшает задержку между использованием предметов. Статус зависит от сервера.";
        if(m instanceof AntiAfk)return UiFont.en?"Performs actions to avoid being marked idle. Check server rules.":"Выполняет действия, чтобы персонаж не считался AFK. Проверь правила сервера.";
        if(m instanceof Arrows)return UiFont.en?"Shows predicted projectile paths. Cheat: visual advantage.":"Показывает прогноз траекторий снарядов. Чит-функция: визуальное преимущество.";
        if(m.name.equalsIgnoreCase("XRay"))return UiFont.en?"Highlights selected blocks through walls. Cheat: yes — hidden world info.":"Подсвечивает выбранные блоки сквозь стены. Чит-функция: да — скрытая информация.";
        return UiFont.en?"No description yet.":"Описание пока не добавлено.";
    }
    private void text(DrawContext c,String value,float x,float centerY,int color){
        UiFont.drawCentered(c,tr,fi,value,x,centerY,U,1f,color);
    }
    private float tw(String value){return UiFont.width(tr,fi,value)*U;}
    private void textRight(DrawContext c,String value,float right,float cy,int color){text(c,value,right-tw(value)/2f,cy,color);}
    private List<Row> rows(Module m,float colDesign){
        List<Row> rows=new ArrayList<>(); float y=HEAD+4;
        for(Setting st:m.settings){
            String label=UiFont.tr(st.name), value=null; float valueW=0;
            if(st instanceof ModeSetting ms){value=UiFont.tr(ms.display());valueW=tw(value)/U+20;}
            else if(st instanceof NumSetting ns){value=ns.display();valueW=tw(value)/U+12;}
            float avail=st instanceof BoolSetting?colDesign-2*PAD-42:colDesign-2*PAD-valueW-12;
            List<String> lines=UiFont.wrap(tr,fi,label,Math.max(46,avail),3);
            float h=st instanceof NumSetting?Math.max(34,lines.size()*LINE+29):Math.max(25,lines.size()*LINE+10);
            rows.add(new Row(st,Math.round(y),Math.round(h),lines,value)); y+=h;
        }
        return rows;
    }
    private int cardHeight(List<Row> rows){int h=s(HEAD+4);for(Row r:rows)h+=s(r.h);return h+s(8);}

    @Override public void render(DrawContext ctx,int mouseX,int mouseY,float delta){
        long now=System.nanoTime();float dt=lastNs==0?.016f:Math.min(.1f,(now-lastNs)/1e9f);lastNs=now;
        Window win=client.getWindow();fbW=win.getFramebufferWidth();fbH=win.getFramebufferHeight();guiScale=win.getScaleFactor();
        U=Math.max(.5f,Math.min(2.6f,Math.min(fbW*.92f/DESIGN_W,fbH*.84f/DESIGN_H)));
        tr=textRenderer;fi=UiFont.face();updateCursor(win);handleInput(dt);
        if(switchRequested){IslandMod.switchStyle(client);return;}
        float ease=1f-(float)Math.pow(1f-openProgress,3);openProgress=Math.min(1f,openProgress+dt*4f);
        int pw=s(DESIGN_W),ph=s(DESIGN_H),px=(fbW-pw)/2,py=(fbH-ph)/2+s((1f-ease)*16);
        int pad=s(PAD),gap=s(12);colW=(pw-2*pad-4*gap)/5;
        int catY=py+s(60),catH=s(32);viewTop=catY+catH+s(10);viewBottom=py+ph-s(16);int viewH=viewBottom-viewTop;
        Cat[] cats=Cat.values();
        List<Card> cards=new ArrayList<>();
        int[] heights=new int[5],counts=new int[5];
        for(int col=0;col<5;col++)for(Module m:IslandMod.MODULES.all)if(catOf(m)==cats[col]){
            List<Row> rs=rows(m,colW/U-2*PAD/U);
            int h=cardHeight(rs);
            cards.add(new Card(m,col,heights[col],h,rs));heights[col]+=h+s(10);counts[col]++;
        }
        for(int col=0;col<5;col++){
            maxScroll[col]=Math.max(0,heights[col]-viewH);
            scrollTo[col]=Math.max(0,Math.min(maxScroll[col],scrollTo[col]));
            scroll[col]+=(scrollTo[col]-scroll[col])*Math.min(1f,dt*16f);
            if(Math.abs(scrollTo[col]-scroll[col])<.3f)scroll[col]=scrollTo[col];
        }
        hits.clear();topHits.clear();ctx.fill(0,0,this.width,this.height,0x4806091A);
        Gfx.alpha=ease;Gfx.begin(ctx,guiScale);
        int rad=s(26),th=s(2);
        for(int k=1;k<=8;k++){int a=Math.round(32*(float)Math.pow(1-k/9f,2));Gfx.ring(ctx,px-k*2,py-k*2,pw+4*k,ph+4*k,rad+k*2,s(2),Gfx.c(a,0x000000));}
        Gfx.rr(ctx,px,py,pw,ph,rad,Gfx.c(225,0x11151E));
        Gfx.rr(ctx,px+th,py+th,pw-2*th,s(120),rad-th,Gfx.c(10,0xFFFFFF));
        Gfx.ring(ctx,px,py,pw,ph,rad,th,Gfx.c(38,0xFFFFFF));
        int hy=py+s(30);
        text(ctx,"WRENCH",px+pad+s(4),hy,TEXT);
        text(ctx,"CLIENT",px+pad+s(4)+tw("WRENCH")+s(12),hy,DIM);
        int chipH=s(30),chipY=hy-chipH/2,right=px+pw-pad;
        String island="ISLAND",fontText="FONT  "+UiFont.faceName(fi),lang=UiFont.en?"EN":"RU";
        int w1=Math.round(tw(island))+s(30),w2=Math.round(tw(fontText))+s(30),w3=Math.round(tw("RU"))+s(30);
        int x1=right-w1,x2=x1-s(10)-w2,x3=x2-s(10)-w3;
        chip(ctx,x1,chipY,w1,chipH,island,K_SWITCH,false);
        chip(ctx,x2,chipY,w2,chipH,fontText,K_FONT,fontOpen);
        chip(ctx,x3,chipY,w3,chipH,lang,K_LANG,false);
        for(int col=0;col<5;col++){
            int x=px+pad+col*(colW+gap);colX[col]=x;
            Gfx.rr(ctx,x,catY,colW,catH,s(14),Gfx.c(28,0xFFFFFF));
            Gfx.ring(ctx,x,catY,colW,catH,s(14),th,Gfx.c(26,0xFFFFFF));
            text(ctx,(UiFont.en?cats[col].en:cats[col].ru).toUpperCase(),x+s(14),catY+catH/2,TEXT);
            String n=Integer.toString(counts[col]);int bw=Math.round(tw(n))+s(14);
            Gfx.rr(ctx,x+colW-bw-s(10),catY+s(7),bw,s(18),s(9),Gfx.c(34,ACCENT));
            text(ctx,n,x+colW-s(10)-bw/2,catY+catH/2,0xFFDCE8FF);
        }
        for(int col=0;col<5;col++){
            Gfx.clip(ctx,colX[col]-s(2),viewTop,colX[col]+colW+s(2),viewBottom);
            for(Card card:cards){
                if(card.col!=col)continue;
                int y=viewTop+card.y-Math.round(scroll[col]);
                if(y+card.h<viewTop||y>viewBottom)continue;
                drawCard(ctx,card,colX[col],y,dt,th);
            }
            Gfx.unclip(ctx);
            if(maxScroll[col]>0){
                int barH=Math.max(s(26),Math.round(viewH*(viewH/(float)(heights[col]))));
                int barY=viewTop+Math.round((viewH-barH)*(scroll[col]/maxScroll[col]));
                Gfx.rr(ctx,colX[col]+colW-s(6),barY,s(3),barH,s(1.5f),Gfx.c(85,0xFFFFFF));
            }
        }
        drawHelp(ctx,dt,th);
        if(fontOpen)drawFontMenu(ctx,x2,chipY+chipH+s(6),th);
        drawMaster(ctx,px,py,pw,ph,chipY,chipH,hy);
        Gfx.end(ctx);Gfx.alpha=1f;
    }

    private void chip(DrawContext c,int x,int y,int w,int h,String label,int kind,boolean active){
        boolean hover=mx>=x&&mx<x+w&&my>=y&&my<y+h;
        Gfx.rr(c,x,y,w,h,h/2f,Gfx.c(active?48:hover?42:34,0xFFFFFF));
        Gfx.ring(c,x,y,w,h,h/2f,s(1),Gfx.c(34,0xFFFFFF));
        text(c,label,x+w/2f,y+h/2f,active?TEXT:0xFFE0E6F2);
        hits.add(new Hit(x,y,x+w,y+h,kind,null,null,0));
    }
    private float anim(Object key,boolean on,float dt){
        Float v=anim.get(key);float target=on?1f:0f;float cur=v==null?target:v;cur+=(target-cur)*Math.min(1f,dt*16f);
        if(Math.abs(target-cur)<.004f)cur=target;anim.put(key,cur);return cur;
    }
    private final java.util.IdentityHashMap<Object,Float> anim=new java.util.IdentityHashMap<>();

    private void toggle(DrawContext c,int x,int y,int w,int h,float t){
        Gfx.rr(c,x,y,w,h,h/2f,Gfx.lerp(0xFF3A414F,0xFF6EA8FF,t));
        float r=h/2f-s(2),cx=x+h/2f+(w-h)*(t),cy=y+h/2f;
        Gfx.disc(c,cx,cy,r,Gfx.c(255,0xFFFFFF));
    }
    private void drawCard(DrawContext c,Card card,int x,int y,float dt,int th){
        Module m=card.module;float t=anim(m,m.isEnabled(),dt);int headH=s(HEAD),padX=s(PAD);
        boolean headHover=mx>=x&&mx<x+colW&&my>=Math.max(y,viewTop)&&my<Math.min(y+headH,viewBottom);
        int fill=Gfx.lerp(0xE91A1F2B,0xF0263448,t);
        Gfx.rr(c,x,y,colW,card.h,s(14),fill);
        Gfx.ring(c,x,y,colW,card.h,s(14),th,Gfx.lerp(0x22FFFFFF,0x668CBFFF,t));
        int cy=y+headH/2;
        String name=shown(m);float questionW=s(32),textRight=x+colW-padX-questionW-s(30);
        List<String> title=UiFont.wrap(tr,fi,name,Math.max(40,(textRight-(x+padX))/U),1);
        text(c,title.get(0),x+padX+(textRight-x-padX)/2,cy,Gfx.lerp(DIM,TEXT,t));
        Gfx.disc(c,textRight+questionW/2f,cy,s(9),Gfx.c(mx>=textRight-s(9)&&mx<=textRight+s(25)&&my>=y&&my<=y+headH?92:58,0xA8B9D5));
        text(c,"?",textRight+questionW/2f,cy,0xFFF4F7FF);
        toggle(c,x+colW-s(44),y+s(8),s(30),s(16),t);
        hits.add(new Hit(Math.round(textRight-s(8)),y,Math.round(textRight+questionW+s(8)),y+headH,K_HELP,m,null,0));
        hits.add(new Hit(x,y,x+colW,y+headH,K_MODULE,m,null,0));
        Gfx.fill(c,x+padX,y+headH,x+colW-padX,y+headH+s(1),Gfx.c(25,0xFFFFFF));
        for(Row row:card.rows){
            int ry=y+s(row.y),rh=s(row.h);
            if(ry+rh<viewTop||ry>viewBottom)continue;
            Setting st=row.setting;
            boolean hov=mx>=x&&mx<x+colW&&my>=Math.max(ry,viewTop)&&my<Math.min(ry+rh,viewBottom);
            if(hov)Gfx.rr(c,x+s(5),ry,colW-s(10),rh,s(8),Gfx.c(14,0xFFFFFF));
            int x0=x+padX,x1=x+colW-padX;
            if(st instanceof NumSetting ns){
                int ty=ry+s(7);for(String line:row.lines){text(c,line,x0+tw(line)/2,ty, DIM);ty+=s(LINE);}
                textRight(c,row.value,x1,ry+rh-s(15),0xFFDCE8FF);
                int tybar=ry+rh-s(7),ta=x0+padX,tb=x1-padX;
                Gfx.rr(c,ta,tybar-s(2),tb-ta,s(4),s(2),Gfx.c(44,0xFFFFFF));
                int fx=ta+Math.round((tb-ta)*(float)ns.fraction());
                Gfx.rr(c,ta,tybar-s(2),fx-ta,s(4),s(2),Gfx.c(230,ACCENT));
                Gfx.disc(c,fx,tybar,s(5),0xFFF6F8FD);
            }else if(st instanceof BoolSetting bs){
                int ty=ry+s(7);for(String line:row.lines){text(c,line,x0+tw(line)/2,ty,DIM);ty+=s(LINE);}
                float bt=anim(st,bs.get(),dt);toggle(c,x1-s(30),ry+rh/2-s(8),s(28),s(16),bt);
            }else if(st instanceof ModeSetting ms){
                int ty=ry+s(7);for(String line:row.lines){text(c,line,x0+tw(line)/2,ty,DIM);ty+=s(LINE);}
                int vw=Math.round(tw(row.value))+s(20),vh=s(22),vx=x1-vw,vy=ry+rh/2-vh/2;
                Gfx.rr(c,vx,vy,vw,vh,vh/2f,Gfx.c(34,ACCENT));
                text(c,row.value,vx+vw/2f,vy+vh/2f,0xFFDCE8FF);
            }
            addHit(x+s(4),ry,x+colW-s(4),ry+rh,K_SETTING,m,st,0);
        }
    }
    private void addHit(int x0,int y0,int x1,int y1,int kind,Module m,Setting st,int idx){
        int a=Math.max(y0,viewTop),b=Math.min(y1,viewBottom);if(b<=a)return;hits.add(new Hit(x0,a,x1,b,kind,m,st,idx));
    }
    private void drawHelp(DrawContext c,float dt,int th){
        Module hovered=null;
        if(!fontOpen&&IslandMod.power)for(Hit h:hits)if(h.kind==K_HELP&&h.in(mx,my)){hovered=h.module;break;}
        if(hovered!=helpTarget){helpTarget=hovered;if(hovered!=null)helpAlpha=0;}
        helpAlpha+=((hovered==null?0f:1f)-helpAlpha)*Math.min(1f,dt*12f);
        if(helpAlpha<.03f||helpTarget==null)return;
        List<String> lines=UiFont.wrap(tr,fi,help(helpTarget),250,5);
        int w=s(280),h=s(24+lines.size()*18+12),x=Math.min(fbW-w-s(10),mx+s(18)),y=Math.min(fbH-h-s(10),my+s(18));
        Gfx.rr(c,x-s(3),y-s(3),w+s(6),h+s(6),s(15),Gfx.c(18,0x000000));
        Gfx.rr(c,x,y,w,h,s(12),Gfx.c(240,0x141821));
        Gfx.ring(c,x,y,w,h,s(12),th,Gfx.c(56,0xFFFFFF));
        text(c,shown(helpTarget),x+s(14)+tw(shown(helpTarget))/2,y+s(12),TEXT);
        int ty=y+s(12+LINE);
        for(String l:lines){text(c,l,x+s(14)+tw(l)/2,ty,0xFFC5CBD8);ty+=s(LINE);}
    }
    private void drawFontMenu(DrawContext c,int x,int y,int th){
        int n=UiFont.faceCount(),ih=s(28),pad=s(8),w=s(236),h=n*ih+2*pad;
        x=Math.min(x,fbW-w-s(8));
        Gfx.rr(c,x-s(4),y-s(4),w+s(8),h+s(8),s(18),Gfx.c(22,0x000000));
        Gfx.rr(c,x,y,w,h,s(14),Gfx.c(244,0x141821));
        Gfx.ring(c,x,y,w,h,s(14),th,Gfx.c(58,0xFFFFFF));
        for(int i=0;i<n;i++){
            int iy=y+pad+i*ih;boolean hov=mx>=x&&mx<x+w&&my>=iy&&my<iy+ih,sel=i==fi;
            if(hov||sel)Gfx.rr(c,x+s(6),iy+s(1),w-s(12),ih-s(2),s(9),Gfx.c(sel?48:26,sel?ACCENT:0xFFFFFF));
            UiFont.drawCentered(c,tr,i,UiFont.faceName(i),x+s(16),iy+ih/2f,U,1f,sel?TEXT:DIM);
            hits.add(new Hit(x,iy,x+w,iy+ih,K_FONTITEM,null,null,i));
        }
        topHits.add(new Hit(x,y,x+w,y+h,-1,null,null,0));
    }
    private void drawMaster(DrawContext c,int px,int py,int pw,int ph,int chipY,int chipH,int hy){
        float p=anim(IslandMod.class,IslandMod.power,.08f);
        int w=s(48)+Math.round(tw(UiFont.en?"OFF":"ВЫКЛ")),x=px+s(20),y=chipY;
        String label=UiFont.en?(IslandMod.power?"ON":"OFF"):(IslandMod.power?"ВКЛ":"ВЫКЛ");
        Gfx.rr(c,x,y,w,chipH,chipH/2f,Gfx.lerp(0xFF202633,0xFF354D70,p));
        text(c,label,x+w/2f,y+chipH/2f,Gfx.lerp(DIM,TEXT,p));
        hits.add(new Hit(x,y,x+w,y+chipH,K_POWER,null,null,0));
    }

    private void updateCursor(Window win){
        double[] xs=new double[1],ys=new double[1];GLFW.glfwGetCursorPos(win.getHandle(),xs,ys);
        mx=(int)Math.round(xs[0]*win.getScaleFactor());my=(int)Math.round(ys[0]*win.getScaleFactor());
    }
    private void handleInput(float dt){
        long handle=client.getWindow().getHandle();
        boolean l=GLFW.glfwGetMouseButton(handle,GLFW.GLFW_MOUSE_BUTTON_LEFT)==GLFW.GLFW_PRESS;
        boolean r=GLFW.glfwGetMouseButton(handle,GLFW.GLFW_MOUSE_BUTTON_RIGHT)==GLFW.GLFW_PRESS;
        boolean tab=GLFW.glfwGetKey(handle,GLFW.GLFW_KEY_TAB)==GLFW.GLFW_PRESS;
        boolean up=GLFW.glfwGetKey(handle,GLFW.GLFW_KEY_UP)==GLFW.GLFW_PRESS,down=GLFW.glfwGetKey(handle,GLFW.GLFW_KEY_DOWN)==GLFW.GLFW_PRESS;
        if(up!=down){int c=columnAt(mx);scrollTo[c]=Math.max(0,Math.min(maxScroll[c],scrollTo[c]+(down?1:-1)*420f*U*dt));}
        if(tab&&!lastTab)switchRequested=true;
        if(l&&!lastL)leftDown();if(r&&!lastR)rightDown();
        if(l&&dragging!=null)drag();
        if(!l)dragging=null;
        lastL=l;lastR=r;lastTab=tab;
    }
    private int columnAt(int x){for(int c=0;c<5;c++)if(x<colX[c]+colW+s(6)*U)return c;return 4;}
    private void leftDown(){
        if(fontOpen){
            for(Hit h:topHits)if(h.kind==K_FONTITEM&&h.in(mx,my)){UiFont.setFace(h.index);fontOpen=false;return;}
            boolean inside=false;for(Hit h:topHits)if(h.kind==-1&&h.in(mx,my))inside=true;
            if(!inside)fontOpen=false;return;
        }
        for(Hit h:hits){
            if(!h.in(mx,my))continue;
            if(!IslandMod.power&&h.kind!=K_POWER)continue;
            switch(h.kind){
                case K_POWER->IslandMod.setPower(!IslandMod.power);
                case K_SWITCH->switchRequested=true;
                case K_FONT->fontOpen=true;
                case K_LANG->UiFont.en=!UiFont.en;
                case K_MODULE->h.module.toggle();
                case K_HELP->{}
                default->{
                    if(h.setting instanceof BoolSetting b)b.toggle();
                    else if(h.setting instanceof ModeSetting ms)ms.cycle();
                    else if(h.setting instanceof NumSetting n){dragging=n;dragX0=h.x0+s(8);dragX1=h.x1-s(8);drag();}
                }
            }return;
        }
    }
    private void rightDown(){
        if(!IslandMod.power||fontOpen){fontOpen=false;return;}
        for(Hit h:hits)if(h.in(mx,my)&&h.setting instanceof ModeSetting ms){ms.set(ms.get()-1);return;}
    }
    private void drag(){
        if(dragging==null||dragX1<=dragX0)return;
        float f=Math.max(0,Math.min(1,(mx-dragX0)/(float)(dragX1-dragX0)));
        dragging.set(dragging.min+f*(dragging.max-dragging.min));
    }
    @Override public boolean mouseScrolled(double mouseX,double mouseY,double horizontalAmount,double verticalAmount){
        scrollTo[columnAt((int)(mouseX*client.getWindow().getScaleFactor()))]=Math.max(0,Math.min(maxScroll[columnAt((int)(mouseX*client.getWindow().getScaleFactor()))],scrollTo[columnAt((int)(mouseX*client.getWindow().getScaleFactor()))]-(float)verticalAmount*56f*U));
        return true;
    }
}