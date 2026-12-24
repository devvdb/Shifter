package org.spud114.shifter;

import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.scheduler.BukkitTask;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Main-thread authored camera scenes and independent world-event timelines. */
public final class StoryDirector implements Listener {
    private final Shifter plugin;
    private final CinematicCameraPrototype legacy;
    private final File file;
    private YamlConfiguration data;
    private final Map<UUID,String> editing = new HashMap<>();
    private final Map<UUID,BukkitTask> previews = new HashMap<>();
    private final Map<String,Runnable> hooks = new HashMap<>();
    private final Map<String,java.util.function.Supplier<Entity>> targets = new HashMap<>();
    private final Map<UUID,Snapshot> dead = new HashMap<>();
    private final Map<String,Boolean> regionInside = new HashMap<>();
    private Run cinematic, live;
    private BukkitTask ticker;
    private String state = "IDLE";
    private boolean armed;
    private int regionClock;
    private final Set<String> firedRegions = new HashSet<>();
    private final Map<UUID,Location> corners = new HashMap<>();

    StoryDirector(Shifter plugin, CinematicCameraPrototype legacy) {
        this.plugin=plugin; this.legacy=legacy;
        file=new File(plugin.getDataFolder(),"director.yml");
        data=new YamlConfiguration();
        try { if(file.isFile()) data.load(file); }
        catch(Exception e) { throw new IllegalStateException("Cannot read director.yml; fix it before editing",e); }
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }
    // Boss managers may register explicitly named actions and changing entity references.
    public void registerAction(String name,Runnable action) { hooks.put(id(name),Objects.requireNonNull(action)); }
    public void registerTarget(String name,java.util.function.Supplier<Entity> target) { targets.put(id(name),Objects.requireNonNull(target)); }
    public boolean cameraActive() { return cinematic!=null; }
    private static String id(String s) {
        if(!s.matches("[a-z0-9_-]{1,40}")) throw new IllegalArgumentException("Use lowercase letters, digits, _ or - (max 40)");
        return s;
    }
    private static void require(boolean b,String message) { if(!b) throw new IllegalArgumentException(message); }
    private static String arg(String[] a,int i) { require(a.length>i,"Missing argument; see /shift scene directorhelp"); return a[i]; }
    private static String tail(String[] a,int i) { arg(a,i); return String.join(" ",Arrays.copyOfRange(a,i,a.length)); }
    private static int integer(String s,int min,int max) { int n=Integer.parseInt(s); require(n>=min&&n<=max,"Number must be "+min+".."+max); return n; }
    private static double number(String s,double min,double max) { double n=Double.parseDouble(s); require(Double.isFinite(n)&&n>=min&&n<=max,"Number must be "+min+".."+max);return n; }
    private static String base(boolean isLive,String name) { return (isLive?"events.":"scenes.")+id(name); }
    private Set<String> names(String root) { ConfigurationSection s=data.getConfigurationSection(root); return s==null?Set.of():s.getKeys(false); }
    boolean hasScene(String name) { return name!=null&&names("scenes").contains(name); }
    private void save() {
        try {
            Files.createDirectories(file.toPath().getParent());
            Path tmp=Files.createTempFile(file.toPath().getParent(),"director-",".tmp");
            try {
                data.save(tmp.toFile());
                try { Files.move(tmp,file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
                catch(AtomicMoveNotSupportedException e) { Files.move(tmp,file.toPath(),StandardCopyOption.REPLACE_EXISTING); }
            } finally { Files.deleteIfExists(tmp); }
        } catch(IOException e) { throw new IllegalStateException("Director save failed",e); }
    }
    private void put(String path,Object value) { data.set(path,value); }
    private void say(Player p,String s) { p.sendMessage("§bDirector: §f"+s); }
    private String selected(Player p,boolean isLive) {
        String path=editing.get(p.getUniqueId());
        require(path!=null&&path.startsWith(isLive?"events.":"scenes.")&&data.isConfigurationSection(path),"Select a "+(isLive?"live event":"scene")+" first");
        return path;
    }
    private static Location loc(Object obj) {
        require(obj instanceof Location,"Missing or unloaded location");
        Location l=((Location)obj).clone();
        require(l.getWorld()!=null&&Double.isFinite(l.getX())&&Double.isFinite(l.getY())&&Double.isFinite(l.getZ()),"Invalid location");
        return l;
    }
    private static Map<String,Object> row(Object... kv) {
        Map<String,Object> m=new LinkedHashMap<>();
        for(int i=0;i<kv.length;i+=2)m.put((String)kv[i],kv[i+1]);
        return m;
    }
    private List<Map<String,Object>> rows(String path) {
        List<Map<String,Object>> out=new ArrayList<>();
        for(Map<?,?> m:data.getMapList(path)) {
            Map<String,Object> item=new LinkedHashMap<>();
            m.forEach((k,v)->item.put(String.valueOf(k),v)); out.add(item);
        }
        return out;
    }
    private static int tick(Map<String,Object> m) {
        Object n=m.get("tick"); require(n instanceof Number,"Missing tick");
        double v=((Number)n).doubleValue(); require(v>=0&&v<=DirectorTimeline.MAX_TICKS&&v==Math.rint(v),"Invalid tick"); return (int)v;
    }
    private record Point(int tick,Location position,boolean cut) {}
    private record Cue(int tick,String type,String value,Location location) {}
    private record Plan(String name,List<Point> points,List<Cue> cues,int duration,Location exit,String next) {
        boolean camera() { return !points.isEmpty(); }
    }
    private Plan plan(String path,boolean camera) {
        require(data.isConfigurationSection(path),"Unknown timeline: "+path);
        List<Point> points=new ArrayList<>();
        if(camera) {
            for(Map<String,Object> m:rows(path+".points")) points.add(new Point(tick(m),loc(m.get("location")),Boolean.TRUE.equals(m.get("cut"))));
            points.sort(Comparator.comparingInt(Point::tick));
            require(points.size()>=2&&points.size()<=128&&points.getFirst().tick==0,"Scene needs 2..128 points starting at 0s");
            for(int i=1;i<points.size();i++) {
                Point a=points.get(i-1),b=points.get(i);
                require(b.tick>a.tick,"Duplicate point time");
                require(a.position.getWorld().equals(b.position.getWorld()),"Use separate chained scenes for cross-world cuts");
                require(b.cut||a.position.distance(b.position)/(b.tick-a.tick)<=4,"Camera exceeds 80 blocks/sec; increase time or add a cut");
            }
        }
        List<Cue> cues=new ArrayList<>();
        for(Map<String,Object> m:rows(path+".cues")) {
            String type=String.valueOf(m.get("type")), value=String.valueOf(m.get("value"));
            Location at=m.get("location")==null?null:loc(m.get("location"));
            validateCue(type,value,camera);
            cues.add(new Cue(tick(m),type,value,at));
        }
        require(cues.size()<=256,"Too many events");
        cues.sort(Comparator.comparingInt(Cue::tick));
        int duration=Math.max(data.getInt(path+".duration"),Math.max(points.isEmpty()?0:points.getLast().tick,cues.isEmpty()?0:cues.getLast().tick));
        require(duration>=0&&duration<=DirectorTimeline.MAX_TICKS,"Invalid duration");
        Location exit=data.get(path+".exit")==null?null:loc(data.get(path+".exit"));
        return new Plan(path.substring(path.indexOf('.')+1),List.copyOf(points),List.copyOf(cues),duration,exit,data.getString(path+".next",""));
    }
    private List<Plan> chain(String name) {
        List<Plan> ps=new ArrayList<>(); Set<String> seen=new HashSet<>();
        while(!name.isBlank()) {
            require(seen.add(name)&&seen.size()<=16,"Scene chain has a loop or more than 16 scenes");
            Plan p=plan(base(false,name),true); ps.add(p); name=p.next;
        }
        return List.copyOf(ps);
    }
    private void validateCue(String type,String value,boolean camera) {
        String[] v=value.split(" ");
        switch(type) {
            case "title","message" -> require(!value.isBlank()&&value.length()<=250,"Expected text (max 250)");
            case "sound" -> { Sound.valueOf(v[0].toUpperCase(Locale.ROOT)); if(v.length>1)number(v[1],0,4);if(v.length>2)number(v[2],0.5,2);require(v.length<=3,"sound NAME [volume] [pitch]"); }
            case "particle" -> { require(List.of("END_ROD","FLAME","CLOUD","PORTAL","EXPLOSION","SMOKE").contains(v[0].toUpperCase(Locale.ROOT)),"Unsupported particle"); if(v.length>1)integer(v[1],1,200); require(v.length<=2,"particle NAME [count]"); }
            case "explosion" -> {number(v[0],0,8);require(v.length<=2&&(v.length==1||List.of("true","false").contains(v[1])),"explosion power [destroy:true|false]");}
            case "action","command" -> id(value);
            case "teleport" -> require(!camera&&value.equals("here"),"Live only: teleport here");
            case "live","scene" -> {id(value); require(camera==type.equals("live"),"Use live in scenes, scene in live events");}
            case "track" -> {require(camera,"Camera only"); require(v.length==2||value.equals("off"),"track player NAME | entity UUID | target ID | here | off"); if(!value.equals("off")){require(List.of("player","entity","target","fixed").contains(v[0]),"Unknown tracking type");if(v[0].equals("entity"))UUID.fromString(v[1]);}}
            case "shake" -> {require(camera&&v.length==2,"shake seconds intensity");number(v[0],0,30);number(v[1],0,5);}
            default -> throw new IllegalArgumentException("Unknown cue: "+type);
        }
    }
    private List<Player> audience(Player p,String[] a,int from) {
        if(a.length<=from||a[from].equalsIgnoreCase("self")) return List.of(p);
        if(a[from].equalsIgnoreCase("all")) {require(a.length==from+1,"all takes no names");return new ArrayList<>(Bukkit.getOnlinePlayers());}
        LinkedHashSet<Player> players=new LinkedHashSet<>();
        for(int i=from;i<a.length;i++) {Player target=Bukkit.getPlayerExact(a[i]);require(target!=null,"Not online: "+a[i]);players.add(target);}
        return List.copyOf(players);
    }
    private boolean eligible(Player p) {
        return p.isOnline()&&!p.isDead()&&p.getGameMode()!=GameMode.SPECTATOR&&!p.isInsideVehicle()
          &&!plugin.getShiftManager().isShifted(p)&&!plugin.getWalkerRideManager().isRiding(p);
    }
    private void ensureTicker() {
        if(ticker==null) ticker=Bukkit.getScheduler().runTaskTimer(plugin,this::pulse,1,1);
    }
    private void startScene(String name,List<Player> viewers,boolean rehearsal,UUID operator) {
        require(plugin.getConfig().getBoolean("cinematic-prototype.enabled",false),"Enable cinematic-prototype.enabled");
        require(cinematic==null&&!legacy.legacyRunning(),"A camera is already active");
        require(!viewers.isEmpty(),"No viewers");
        for(Player p:viewers)require(eligible(p),"Incompatible player: "+p.getName());
        Run r=new Run(chain(name),viewers,rehearsal,true,operator);
        cinematic=r;
        try { r.beginCamera(); ensureTicker(); state="PLAYING "+name; }
        catch(RuntimeException e) { finish(r,false);throw e; }
    }
    private void startLive(String name,List<Player> viewers,boolean rehearsal,UUID operator) {
        require(live==null,"A live timeline is already active");
        live=new Run(List.of(plan(base(true,name),false)),viewers,rehearsal,false,operator);
        ensureTicker();
    }
    private final class Run {
        final UUID operator; final List<Plan> plans; final List<Player> viewers; final boolean rehearsal,cameraRun;
        final Map<UUID,Snapshot> snapshots=new LinkedHashMap<>();
        int index,tick; Entity camera; boolean paused; String track="off"; Location fixed;
        int shakeEnd; double shakePower; float yaw,pitch;
        Run(List<Plan> plans,List<Player> viewers,boolean rehearsal,boolean cameraRun,UUID operator) {
            this.operator=operator;this.plans=plans;this.viewers=new ArrayList<>(viewers);this.rehearsal=rehearsal;this.cameraRun=cameraRun;
            if(cameraRun) for(Player p:viewers)snapshots.put(p.getUniqueId(),new Snapshot(p));
        }
        Plan current(){return plans.get(index);}
        void beginCamera() {
            Location start=current().points.getFirst().position.clone();
            start.getChunk().load();
            String backend=plugin.getConfig().getString("cinematic-prototype.camera-backend","item_display");
            if("armor_stand".equalsIgnoreCase(backend)) camera=start.getWorld().spawn(start,ArmorStand.class,e->{e.setVisible(false);e.setMarker(true);e.setGravity(false);e.setInvulnerable(true);e.setPersistent(false);e.setSilent(true);});
            else camera=start.getWorld().spawn(start,ItemDisplay.class,e->{e.setGravity(false);e.setInvulnerable(true);e.setPersistent(false);e.setSilent(true);e.setTeleportDuration(2);});
            for(Player p:viewers) {
                p.setGameMode(GameMode.SPECTATOR);
                require(p.teleport(start),"Camera teleport rejected for "+p.getName());
                p.setSpectatorTarget(camera);
            }
            yaw=start.getYaw();pitch=start.getPitch();
        }
        void step() {
            if(paused)return;
            if(cameraRun) {
                require(camera!=null&&camera.isValid(),"Camera removed");
                for(Player p:viewers) require(p.isOnline()&&!p.isDead()&&p.getGameMode()==GameMode.SPECTATOR&&camera.equals(p.getSpectatorTarget()),"Viewer left cinematic: "+p.getName());
                Location pos=sample(current(),tick);
                if(track.equals("off")) {yaw=pos.getYaw();pitch=pos.getPitch();}
                else {
                    Location to=tracking();
                    if(to!=null&&to.getWorld().equals(pos.getWorld())) {
                        float[] look=CameraPath.lookAt(pos.getX(),pos.getY(),pos.getZ(),to.getX(),to.getY(),to.getZ());
                        yaw=(float)CameraPath.angle(yaw,look[0],0.3);pitch+=(look[1]-pitch)*0.3f;
                    }
                }
                pos.setYaw(yaw);pos.setPitch(pitch);
                if(tick<shakeEnd){pos.setYaw(yaw+(float)(Math.sin(tick*1.7)*shakePower));pos.setPitch((float)Math.max(-90,Math.min(90,pitch+Math.cos(tick*2.1)*shakePower)));}
                boolean cut=current().points.stream().anyMatch(k->k.cut&&k.tick==tick);
                if(cut&&camera instanceof ItemDisplay d)d.setTeleportDuration(0);
                if(!pos.getChunk().isLoaded())pos.getChunk().load();
                require(camera.teleport(pos),"Camera movement rejected");
                if(!cut&&camera instanceof ItemDisplay d&&d.getTeleportDuration()!=2)d.setTeleportDuration(2);
            }
            for(Cue cue:current().cues)if(cue.tick==tick){fire(this,cue);if(cameraRun?cinematic!=this:live!=this)return;}
            if(tick++>=current().duration){
                if(cameraRun&&index+1<plans.size()){
                    Entity old=camera; index++;tick=0;track="off";shakeEnd=0;
                    try{beginCamera();}finally{if(old!=null)old.remove();}
                }else finish(this,true);
            }
        }
        Location tracking() {
            if(track.equals("off"))return null;
            String[] a=track.split(" ",2);
            Entity e=switch(a[0]){case "player"->Bukkit.getPlayerExact(a[1]);case "entity"->Bukkit.getEntity(UUID.fromString(a[1]));case "target"->targets.containsKey(a[1])?targets.get(a[1]).get():null;default->null;};
            if(a[0].equals("fixed"))return fixed;
            return e==null||!e.isValid()?null:e instanceof LivingEntity l?l.getEyeLocation():e.getLocation();
        }
    }
    private static Location sample(Plan p,int tick) {
        List<DirectorTimeline.Key> keys=p.points.stream().map(k->new DirectorTimeline.Key(k.tick,new CameraPath.Pose(k.position.getX(),k.position.getY(),k.position.getZ(),k.position.getYaw(),k.position.getPitch()),k.cut)).toList();
        CameraPath.Pose pose=DirectorTimeline.sample(keys,tick);
        return new Location(p.points.getFirst().position.getWorld(),pose.x(),pose.y(),pose.z(),pose.yaw(),pose.pitch());
    }
    private void fire(Run r,Cue c) {
        String[] v=c.value.split(" "); Location at=c.location;
        switch(c.type) {
            case "title" -> {String[] t=c.value.split("[|]",2); for(Player p:r.viewers)if(p.isOnline())p.sendTitle(ChatColor.translateAlternateColorCodes('&',t[0]),t.length==2?ChatColor.translateAlternateColorCodes('&',t[1]):"",5,40,10);}
            case "message" -> {for(Player p:r.viewers)if(p.isOnline())p.sendMessage(ChatColor.translateAlternateColorCodes('&',c.value));}
            case "sound" -> {for(Player p:r.viewers)if(p.isOnline())p.playSound(at!=null?at:p.getLocation(),Sound.valueOf(v[0].toUpperCase(Locale.ROOT)),v.length>1?Float.parseFloat(v[1]):1,v.length>2?Float.parseFloat(v[2]):1);}
            case "particle" -> {require(at!=null,"Particle location missing");Particle particle=Particle.valueOf(v[0].toUpperCase(Locale.ROOT));int count=v.length>1?Integer.parseInt(v[1]):20;if(r.rehearsal){for(Player p:r.viewers)if(p.isOnline()&&p.getWorld().equals(at.getWorld()))p.spawnParticle(particle,at,count,0.3,0.3,0.3,0);}else at.getWorld().spawnParticle(particle,at,count,0.3,0.3,0.3,0);}
            case "explosion" -> {require(at!=null,"Explosion location missing");if(r.rehearsal){for(Player p:r.viewers)if(p.isOnline()&&p.getWorld().equals(at.getWorld()))p.spawnParticle(Particle.EXPLOSION,at,8,0.4,0.4,0.4,0);}else at.getWorld().createExplosion(at,Float.parseFloat(v[0]),false,v.length==2&&Boolean.parseBoolean(v[1]));}
            case "command" -> {
                if(!r.rehearsal){
                    String command=data.getString("approved."+c.value,"");
                    require(!command.isBlank(),"Command not approved: "+c.value);
                    Player operator=Bukkit.getPlayer(r.operator);
                    require(operator!=null&&operator.isOnline()&&operator.isOp(),"Authorizing operator offline or no longer OP");
                    require(operator.performCommand(command),"Approved command failed: "+c.value);
                }
            }
            case "teleport" -> {
                if(!r.rehearsal){
                    require(at!=null&&safeExit(at),"Unsafe teleport destination");
                    for(Player p:r.viewers)if(eligible(p)){require(p.teleport(at),"Teleport rejected for "+p.getName());p.setFallDistance(0);}
                }
            }
            case "action" -> {if(!r.rehearsal){Runnable hook=hooks.get(c.value);require(hook!=null,"Unregistered action "+c.value);hook.run();}}
            case "track" -> {r.track=c.value;r.fixed=at;}
            case "shake" -> {r.shakeEnd=r.tick+DirectorTimeline.ticks(v[0]);r.shakePower=Double.parseDouble(v[1]);}
            case "live" -> {if(!r.rehearsal)startLive(c.value,r.viewers,false,r.operator);}
            case "scene" -> {if(!r.rehearsal)startScene(c.value,r.viewers,false,r.operator);}
            default -> throw new IllegalStateException("Unknown cue "+c.type);
        }
    }
    private void pulse() {
        Run a=cinematic,b=live;
        for(Run r:Arrays.asList(a,b)) if(r!=null&&(r==cinematic||r==live)) {
            try{r.step();}catch(RuntimeException e){plugin.getLogger().warning("Director interrupted: "+e);finish(r,false);}
        }
        if(armed&&++regionClock>=10){regionClock=0;checkRegions();}
        if(cinematic==null&&live==null&&!armed&&ticker!=null){ticker.cancel();ticker=null;}
    }
    private void finish(Run r,boolean success) {
        if(r.cameraRun) {
            if(cinematic!=r)return;cinematic=null;
            for(Player p:r.viewers) {
                Snapshot snap=r.snapshots.get(p.getUniqueId());
                if(snap==null)continue;
                try {
                    if(p.isDead()){dead.put(p.getUniqueId(),snap);continue;}
                    snap.restore(p,success&&!r.rehearsal?r.current().exit:null);
                }catch(RuntimeException e){plugin.getLogger().warning("Viewer restore failed: "+p.getName()+" "+e);}
            }
            if(r.camera!=null)r.camera.remove();
        }else if(live==r)live=null;
        state=(success?"COMPLETED ":"CANCELLED ")+r.current().name;
    }
    private static boolean safeExit(Location l) {
        return l.getWorld()!=null&&l.getBlock().isPassable()&&l.clone().add(0,1,0).getBlock().isPassable()
            &&l.clone().subtract(0,1,0).getBlock().getType().isSolid()
            &&!List.of(Material.LAVA,Material.FIRE,Material.SOUL_FIRE,Material.CACTUS,Material.MAGMA_BLOCK).contains(l.getBlock().getType())
            &&!List.of(Material.CACTUS,Material.MAGMA_BLOCK,Material.CAMPFIRE,Material.SOUL_CAMPFIRE).contains(l.clone().subtract(0,1,0).getBlock().getType());
    }
    private record Snapshot(Location at,GameMode mode,boolean allow,boolean flying,boolean gravity,boolean invulnerable,float walk,float fly) {
        Snapshot(Player p){this(p.getLocation().clone(),p.getGameMode(),p.getAllowFlight(),p.isFlying(),p.hasGravity(),p.isInvulnerable(),p.getWalkSpeed(),p.getFlySpeed());}
        void restore(Player p,Location exit){
            if(p.getGameMode()==GameMode.SPECTATOR)p.setSpectatorTarget(null);
            p.setGameMode(mode);p.setAllowFlight(allow);p.setFlying(allow&&flying);p.setGravity(gravity);p.setInvulnerable(invulnerable);p.setWalkSpeed(walk);p.setFlySpeed(fly);
            Location destination=exit!=null&&safeExit(exit)?exit:at;
            if(!p.teleport(destination)&&destination!=at)p.teleport(at);
            p.setFallDistance(0);
        }
    }
    public void cancel() {
        if(cinematic!=null)finish(cinematic,false);if(live!=null)finish(live,false);
        for(BukkitTask task:previews.values())task.cancel();previews.clear();
        armed=false;regionInside.clear();if(ticker!=null)ticker.cancel();ticker=null;
    }
    @EventHandler public void quit(PlayerQuitEvent e){Player p=e.getPlayer();hide(p);if(cinematic!=null&&cinematic.viewers.contains(p))finish(cinematic,false);editing.remove(p.getUniqueId());corners.remove(p.getUniqueId());}
    @EventHandler public void death(PlayerDeathEvent e){Player p=e.getEntity();hide(p);if(cinematic!=null&&cinematic.viewers.contains(p))finish(cinematic,false);}
    @EventHandler public void respawn(PlayerRespawnEvent e){Snapshot s=dead.remove(e.getPlayer().getUniqueId());if(s!=null){e.setRespawnLocation(s.at);Bukkit.getScheduler().runTask(plugin,()->s.restore(e.getPlayer(),null));}}
    private void hide(Player p){BukkitTask t=previews.remove(p.getUniqueId());if(t!=null)t.cancel();}
    private void preview(Player p,String name){
        Plan plan=plan(base(false,name),true);hide(p);
        previews.put(p.getUniqueId(),Bukkit.getScheduler().runTaskTimer(plugin,()->{
            if(!p.isOnline()){hide(p);return;}
            if(!p.getWorld().equals(plan.points.getFirst().position.getWorld()))return;
            for(int i=0;i<=100;i++)p.spawnParticle(Particle.END_ROD,sample(plan,(int)((long)plan.points.getLast().tick*i/100)),1,0,0,0,0);
            for(Point k:plan.points){
                p.spawnParticle(Particle.DUST,k.position,3,0.1,0.1,0.1,0,new Particle.DustOptions(Color.RED,1.5f));
                for(int i=1;i<=5;i++)p.spawnParticle(Particle.DUST,k.position.clone().add(k.position.getDirection().multiply(i*0.4)),1,0,0,0,0,new Particle.DustOptions(Color.BLUE,1));
            }
        },0,20));
    }
    private void checkRegions(){
        if(live!=null||cinematic!=null)return;
        for(String name:names("regions")){
            if(firedRegions.contains(name))continue;
            String root="regions."+name;
            try {
                Location a=loc(data.get(root+".a")),b=loc(data.get(root+".b"));
                int count=0; List<Player> group=new ArrayList<>();
                for(Player p:Bukkit.getOnlinePlayers())if(eligible(p)){
                    group.add(p);Location l=p.getLocation();
                    if(l.getWorld().equals(a.getWorld())&&l.getX()>=Math.min(a.getX(),b.getX())&&l.getX()<Math.max(a.getX(),b.getX())+1
                       &&l.getY()>=Math.min(a.getY(),b.getY())&&l.getY()<Math.max(a.getY(),b.getY())+1
                       &&l.getZ()>=Math.min(a.getZ(),b.getZ())&&l.getZ()<Math.max(a.getZ(),b.getZ())+1)count++;
                }
                boolean inside=count>=data.getInt(root+".count",1);
                boolean was=regionInside.getOrDefault(name,false);regionInside.put(name,inside);
                if(inside&&!was){
                    String type=data.getString(root+".type","live"),target=data.getString(root+".target","");
                    UUID operator=UUID.fromString(data.getString(root+".operator",""));if(type.equals("scene"))startScene(target,group,false,operator);else startLive(target,group,false,operator);
                    firedRegions.add(name);break;
                }
            }catch(RuntimeException e){firedRegions.add(name);plugin.getLogger().warning("Region "+name+" disabled until reset: "+e);}
        }
    }
    private void editPoint(Player p,String[] a) {
        String path=selected(p,false)+".points",op=arg(a,2);List<Map<String,Object>> list=rows(path);
        list.sort(Comparator.comparingInt(StoryDirector::tick));
        if(op.equals("list")){for(int i=0;i<list.size();i++)say(p,(i+1)+": "+tick(list.get(i))/20.0+"s "+loc(list.get(i).get("location"))+(Boolean.TRUE.equals(list.get(i).get("cut"))?" CUT":""));return;}
        if(op.equals("add")||op.equals("cut")){
            int t=DirectorTimeline.ticks(arg(a,3));require(list.size()<128,"Maximum 128 points");
            require(list.stream().noneMatch(k->tick(k)==t),"Point already at that time");list.add(row("tick",t,"location",p.getEyeLocation(),"cut",op.equals("cut")));
        }else{
            int i=integer(arg(a,3),1,list.size())-1;
            switch(op){
                case "remove"->list.remove(i);
                case "update"->list.get(i).put("location",p.getEyeLocation());
                case "time"->{int t=DirectorTimeline.ticks(arg(a,4));for(int j=0;j<list.size();j++)require(j==i||tick(list.get(j))!=t,"Duplicate point time");list.get(i).put("tick",t);}
                case "swap"->{int j=integer(arg(a,4),1,list.size())-1;Object l=list.get(i).get("location");list.get(i).put("location",list.get(j).get("location"));list.get(j).put("location",l);}
                default->throw new IllegalArgumentException("point add|cut <seconds>; list; remove|update <index>; time <index> <seconds>; swap <index> <index>");
            }
        }
        list.sort(Comparator.comparingInt(StoryDirector::tick));put(path,list);save();say(p,"Saved "+list.size()+" points");
    }
    private void editCue(Player p,String path,String[] a,int at,boolean camera){
        String op=arg(a,at);List<Map<String,Object>> list=rows(path+".cues");
        list.sort(Comparator.comparingInt(StoryDirector::tick));
        if(op.equals("list")){for(int i=0;i<list.size();i++)say(p,(i+1)+": "+tick(list.get(i))/20.0+"s "+list.get(i).get("type")+" "+list.get(i).get("value"));return;}
        if(op.equals("remove"))list.remove(integer(arg(a,at+1),1,list.size())-1);
        else if(op.equals("add")){
            require(list.size()<256,"Maximum 256 cues");
            int t=DirectorTimeline.ticks(arg(a,at+1));String type=arg(a,at+2).toLowerCase(Locale.ROOT),value=tail(a,at+3);
            Location location=p.getLocation();
            if(type.equals("track")&&value.equals("here"))value="fixed here";
            validateCue(type,value,camera);
            if(type.equals("action"))require(hooks.containsKey(value),"Action not registered: "+value);
            if(type.equals("command"))require(data.contains("approved."+value),"Command not approved: "+value);
            list.add(row("tick",t,"type",type,"value",value,"location",location));
        }else throw new IllegalArgumentException("event add <seconds> <type> <value> | list | remove <index>");
        list.sort(Comparator.comparingInt(StoryDirector::tick));put(path+".cues",list);save();say(p,"Saved "+list.size()+" cues");
    }
    private void create(Player p,boolean isLive,String name){
        String path=base(isLive,name);require(!data.contains(path),"Already exists");
        data.createSection(path);put(path+".duration",0);editing.put(p.getUniqueId(),path);save();say(p,"Created and selected "+name);
    }
    private void select(Player p,boolean isLive,String name){
        String path=base(isLive,name);require(data.isConfigurationSection(path),"Unknown timeline");editing.put(p.getUniqueId(),path);say(p,"Selected "+name);
    }
    private void cloneScene(Player p,String from,String to,boolean rename){
        String a=base(false,from),b=base(false,to);require(data.isConfigurationSection(a)&&!data.contains(b),"Source missing or destination exists");
        ConfigurationSection s=data.getConfigurationSection(a);for(String key:s.getKeys(true))if(!s.isConfigurationSection(key))put(b+"."+key,s.get(key));
        if(rename){
            for(String n:names("scenes"))if(from.equals(data.getString("scenes."+n+".next")))put("scenes."+n+".next",to);
            for(String n:names("regions"))if("scene".equals(data.getString("regions."+n+".type"))&&from.equals(data.getString("regions."+n+".target")))put("regions."+n+".target",to);
            for(String n:names("events")){String path="events."+n+".cues";List<Map<String,Object>> list=rows(path);boolean changed=false;for(var cue:list)if("scene".equals(cue.get("type"))&&from.equals(cue.get("value"))){cue.put("value",to);changed=true;}if(changed)put(path,list);}
            put(a,null);editing.replaceAll((k,v)->v.equals(a)?b:v);
        }
        editing.put(p.getUniqueId(),b);save();say(p,rename?"Renamed":"Duplicated");
    }
    private void region(Player p,String[] a){
        String op=arg(a,2);
        switch(op){
            case "pos1"->{corners.put(p.getUniqueId(),p.getLocation().getBlock().getLocation());say(p,"First corner set");}
            case "pos2"->{String name=id(arg(a,3));Location l=corners.get(p.getUniqueId()),b=p.getLocation().getBlock().getLocation();require(l!=null&&l.getWorld().equals(b.getWorld()),"Set pos1 in this world first");
                String type=arg(a,4),target=id(arg(a,5));require(List.of("scene","live").contains(type),"Choose scene or live");
                plan(base(type.equals("live"),target),type.equals("scene"));
                String root="regions."+name;put(root+".a",l);put(root+".b",b);put(root+".type",type);put(root+".target",target);put(root+".operator",p.getUniqueId().toString());put(root+".count",a.length>6?integer(a[6],1,100):1);save();say(p,"Region saved; arm it when ready");}
            case "arm"->{armed=true;regionInside.clear();ensureTicker();say(p,"Regions armed until shutdown/arc change");}
            case "disarm"->{armed=false;say(p,"Regions disarmed");}
            case "reset"->{if(a.length>3){firedRegions.remove(arg(a,3));regionInside.remove(a[3]);}else{firedRegions.clear();regionInside.clear();}say(p,"Region reset");}
            case "remove"->{put("regions."+id(arg(a,3)),null);save();say(p,"Region removed");}
            case "list"->say(p,"Regions: "+String.join(", ",names("regions"))+"; armed="+armed+"; fired="+firedRegions);
            default->throw new IllegalArgumentException("region pos1|pos2 <id> <scene|live> <target> [count]|arm|disarm|reset|list|remove");
        }
    }
    /** Returns false for legacy commands, allowing the original handler to run. */
    boolean command(Player p,String[] a){
        String op=a[1].toLowerCase(Locale.ROOT);
        if(!List.of("directorhelp","create","edit","point","event","exitpoint","chain","duration","rename","duplicate","delete","live","region","camera","approve").contains(op))return false;
        if(!p.isOp())return true;
        String before=data.saveToString();
        try{
            switch(op){
                case "directorhelp"->say(p,"create/edit <id>; point add/cut <sec>, list, update/remove/time/swap <index>; event add/list/remove; exitpoint set/clear/show; chain <id|clear>; duration <sec>; rename/duplicate <old> <new>; delete <id> confirm; camera play/rehearse/preview/list/hide/stop/state/pause/resume; live create/edit/cue/start/stop/list; region pos1/pos2/arm/disarm/reset/list");
                case "create"->create(p,false,arg(a,2));
                case "edit"->select(p,false,arg(a,2));
                case "point"->editPoint(p,a);
                case "event"->editCue(p,selected(p,false),a,2,true);
                case "duration"->{put(selected(p,false)+".duration",DirectorTimeline.ticks(arg(a,2)));save();say(p,"Duration saved");}
                case "exitpoint"->{String path=selected(p,false)+".exit";switch(arg(a,2)){case "set"->{Location l=p.getLocation();require(safeExit(l),"Stand in a safe clear destination on solid ground");put(path,l);save();say(p,"Exit saved");}case "clear"->{put(path,null);save();say(p,"Exit cleared");}case "show"->say(p,String.valueOf(data.get(path)));default->throw new IllegalArgumentException("exitpoint set|clear|show");}}
                case "chain"->{String path=selected(p,false);String next=arg(a,2);if(!next.equals("clear"))require(hasScene(next),"Unknown next scene");put(path+".next",next.equals("clear")?null:next);save();say(p,"Chain saved (validated at playback)");}
                case "duplicate","rename"->cloneScene(p,arg(a,2),arg(a,3),op.equals("rename"));
                case "delete"->{require(arg(a,3).equals("confirm"),"delete <name> confirm");put(base(false,arg(a,2)),null);save();say(p,"Deleted; check chains and region references");}
                case "region"->region(p,a);
                case "approve"->{String sub=arg(a,2);switch(sub){
                    case "set"->{String key=id(arg(a,3));String cmd=tail(a,4);if(cmd.startsWith("/"))cmd=cmd.substring(1);require(!cmd.isBlank()&&cmd.length()<=256,"Invalid command");put("approved."+key,cmd);save();say(p,"Approved exact command "+key+": "+cmd);}
                    case "remove"->{put("approved."+id(arg(a,3)),null);save();say(p,"Approval removed");}
                    case "list"->say(p,"Approved commands: "+String.join(", ",names("approved")));
                    default->throw new IllegalArgumentException("approve set <id> <command> | remove <id> | list");
                }}
                case "live"->{String sub=arg(a,2);switch(sub){
                    case "create"->create(p,true,arg(a,3));case "edit"->select(p,true,arg(a,3));case "cue"->editCue(p,selected(p,true),a,3,false);
                    case "duration"->{put(selected(p,true)+".duration",DirectorTimeline.ticks(arg(a,3)));save();say(p,"Duration saved");}
                    case "list"->say(p,"Live timelines: "+String.join(", ",names("events")));
                    case "start","rehearse"->startLive(arg(a,3),audience(p,a,4),sub.equals("rehearse"),p.getUniqueId());
                    case "stop"->{if(live!=null)finish(live,false);}
                    case "state"->say(p,live==null?"No live timeline":live.current().name+" "+live.tick/20.0+"s");
                    case "pause","resume"->{require(live!=null,"No live timeline");live.paused=sub.equals("pause");}
                    default->throw new IllegalArgumentException("live create/edit/cue/start/rehearse/duration/list/stop/state/pause/resume");
                }}
                case "camera"->{String sub=arg(a,2);String name=a.length>3?a[3]:null;
                    switch(sub){
                        case "list"->{say(p,"Authored scenes: "+String.join(", ",names("scenes")));return false;}
                        case "play","preview"->{if(!hasScene(name))return false;if(sub.equals("play"))startScene(name,audience(p,a,4),false,p.getUniqueId());else preview(p,name);}
                        case "rehearse"->startScene(arg(a,3),List.of(p),true,p.getUniqueId());
                        case "hide"->{hide(p);return false;}
                        case "state"->{say(p,cinematic==null?state:cinematic.current().name+" "+cinematic.tick/20.0+"s");return false;}
                        case "stop"->{if(cinematic==null)return false;finish(cinematic,false);}
                        case "pause","resume"->{require(cinematic!=null,"No authored scene running");cinematic.paused=sub.equals("pause");}
                        case "seek"->{require(cinematic!=null&&cinematic.rehearsal,"Seek available only in rehearsal");int t=DirectorTimeline.ticks(arg(a,3));require(t<=cinematic.current().duration,"Past end");cinematic.tick=t;cinematic.track="off";cinematic.shakeEnd=0;cinematic.paused=false;}
                        default->{return false;}
                    }
                }
            }
        }catch(RuntimeException e){
            try{data.loadFromString(before);}catch(Exception ignored){}
            say(p,"§c"+e.getMessage());plugin.getLogger().fine("Director command: "+e);
        }
        return true;
    }
    List<String> complete(String[] a){
        if(a.length<3)return List.of();
        String op=a[1],sub=a[2];
        if(a.length==3)return switch(op){
            case "camera"->List.of("play","rehearse","preview","list","hide","stop","state","pause","resume","seek");
            case "point"->List.of("add","cut","list","remove","update","time","swap");
            case "event"->List.of("add","list","remove");
            case "exitpoint"->List.of("set","clear","show");
            case "edit","rename","duplicate","delete","chain"->new ArrayList<>(names("scenes"));
            case "live"->List.of("create","edit","cue","duration","start","rehearse","list","state","stop","pause","resume");
            case "approve"->List.of("set","remove","list");
            case "region"->List.of("pos1","pos2","arm","disarm","reset","list","remove");
            default->List.of();
        };
        if(a.length==4&&op.equals("camera")&&List.of("play","preview","rehearse").contains(sub))return new ArrayList<>(names("scenes"));
        if(a.length==4&&op.equals("live")&&List.of("start","edit","rehearse").contains(sub))return new ArrayList<>(names("events"));
        if(a.length==4&&op.equals("live")&&sub.equals("cue"))return List.of("add","list","remove");
        if((a.length==5&&op.equals("event")&&sub.equals("add"))||(a.length==6&&op.equals("live")&&sub.equals("cue")&&a[3].equals("add")))return List.of("title","message","sound","particle","explosion","action","command",op.equals("live")?"scene":"live","track","shake","teleport");
        if(a.length>=5&&(op.equals("camera")&&sub.equals("play")||op.equals("live")&&sub.equals("start"))){List<String> list=new ArrayList<>(List.of("all","self"));for(Player p:Bukkit.getOnlinePlayers())list.add(p.getName());return list;}
        return List.of();
    }
}
