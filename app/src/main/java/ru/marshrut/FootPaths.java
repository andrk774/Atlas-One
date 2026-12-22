package ru.marshrut;
import android.util.Xml;
import java.io.*;
import java.util.*;
import org.xmlpull.v1.XmlPullParser;

/** Small local OSM XML extracts. Only explicitly walkable ways with public access. */
final class FootPaths {
    static final class Node {
        final double lat,lon;
        final List<Node> links=new ArrayList<>();
        Node prev;double distance=Double.POSITIVE_INFINITY;
        Node(double lat,double lon){this.lat=lat;this.lon=lon;}
        double length(Node b){
            double x=(b.lon-lon)*Math.cos(Math.toRadians((lat+b.lat)*0.5));
            return 111195*Math.hypot(x,b.lat-lat);
        }
        double heading(Node b){return Math.toDegrees(Math.atan2((b.lon-lon)*Math.cos(Math.toRadians(lat)),b.lat-lat));}
    }
    static final class Step implements Comparable<Step>{
        final Node n;final double cost;
        Step(Node n){this.n=n;cost=n.distance;}
        public int compareTo(Step s){return Double.compare(cost,s.cost);}
    }
    static String attr(XmlPullParser parser,String key)throws IOException{
        String value=parser.getAttributeValue(null,key);
        if(value==null)throw new IOException("Не заполнено поле OSM · "+key);
        return value;
    }
    final Map<Long,Node> map=new HashMap<>();
    static FootPaths read(InputStream stream)throws Exception{
        if(stream==null)throw new IOException("Не удалось открыть карту");
        XmlPullParser xml=Xml.newPullParser();
        xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        xml.setInput(stream,"UTF-8");
        FootPaths graph=new FootPaths();
        boolean way=false,walkable=false,denied=false,osm=false;
        List<Long> refs=new ArrayList<>();
        int links=0,events=0;
        for(int event=xml.nextToken();event!=XmlPullParser.END_DOCUMENT;event=xml.nextToken()){
            if(Thread.interrupted())throw new InterruptedIOException();
            if(event==XmlPullParser.DOCDECL||event==XmlPullParser.ENTITY_REF)throw new IOException("Нужен XML без DTD");
            if(++events>1500000||xml.getDepth()>8)throw new IOException("Выберите меньшую область карты");
            String type=xml.getName();
            if(event==XmlPullParser.START_TAG){
                if(xml.getDepth()==1)osm="osm".equals(type);
                if(!osm)throw new IOException("Нужен файл .osm в формате XML");
                if("node".equals(type)){
                    double lat=Double.parseDouble(attr(xml,"lat")),lon=Double.parseDouble(attr(xml,"lon"));
                    if(!(Math.abs(lat)<=90&&Math.abs(lon)<=180)||graph.map.size()>=75000)
                        throw new IOException("Проверьте координаты и размер карты");
                    if(graph.map.put(Long.valueOf(attr(xml,"id")),new Node(lat,lon))!=null)throw new IOException("Повтор узла");
                }else if("way".equals(type)){
                    way=true;walkable=false;denied=false;refs.clear();
                }else if(way&&"nd".equals(type)){
                    if(++links>150000)throw new IOException("Слишком много дорог");
                    refs.add(Long.valueOf(attr(xml,"ref")));
                }else if(way&&"tag".equals(type)){
                    String k=attr(xml,"k"),v=attr(xml,"v");
                    if(k.equals("highway"))walkable=v.matches("footway|pedestrian|path|steps|living_street|residential");
                    if(k.matches("access|foot")&&!v.matches("yes|public|designated|permissive"))denied=true;
                    if(k.equals("oneway:foot")&&!v.equals("no"))denied=true;
                }
            }else if(event==XmlPullParser.END_TAG&&"way".equals(type)){
                if(walkable&&!denied){
                    Node prev=null;
                    for(Long id:refs){
                        Node n=graph.map.get(id);
                        if(prev!=null&&n!=null&&n!=prev){prev.links.add(n);n.links.add(prev);}
                        prev=n;
                    }
                }
                way=false;
            }
        }
        return graph;
    }
    Node closest(Node loc)throws IOException{
        Node nearest=null;double distance=150;
        for(Node candidate:map.values())if(!candidate.links.isEmpty()){
            double d=loc.length(candidate);if(d<distance){distance=d;nearest=candidate;}
        }
        if(nearest==null)throw new IOException("В радиусе 150 м нет доступного узла. Выберите другую область OSM.");
        return nearest;
    }
    String via(org.json.JSONArray stops)throws Exception{
        if(stops.length()<2)throw new IOException("Добавьте начальную и конечную точки");
        StringBuilder result=new StringBuilder();
        for(int i=1;i<stops.length();i++){
            org.json.JSONArray a=stops.getJSONArray(i-1),b=stops.getJSONArray(i);
            result.append(a.getString(0)).append(" → ").append(b.getString(0)).append("\n");
            if(!Gpx.linked(a,b)){result.append("Разрыв трека GPX\n\n");continue;}
            try{
                String path=route(new double[]{a.getDouble(1),a.getDouble(2)},new double[]{b.getDouble(1),b.getDouble(2)});
                result.append(path);
            }catch(InterruptedIOException cancelled){throw cancelled;}
            catch(IOException notFound){result.append("Участок недоступен • ").append(notFound.getMessage());}
            result.append("\n\n");
        }
        return result.toString();
    }
    String route(double[] start,double[] finish)throws IOException{
        for(Node node:map.values()){node.prev=null;node.distance=Double.POSITIVE_INFINITY;}
        Node from=closest(new Node(start[0],start[1])),to=closest(new Node(finish[0],finish[1]));
        PriorityQueue<Step> queue=new PriorityQueue<>();
        from.distance=0;queue.add(new Step(from));
        while(!queue.isEmpty()){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            Step next=queue.remove();Node n=next.n;
            if(next.cost!=n.distance)continue;
            if(n==to)break;
            for(Node other:n.links){
                double d=n.distance+n.length(other);
                if(d<other.distance){other.prev=n;other.distance=d;queue.add(new Step(other));}
            }
        }
        if(!Double.isFinite(to.distance))throw new IOException("На карте нет связного пешеходного пути");
        List<Node> path=new ArrayList<>();
        for(Node n=to;n!=null;n=n.prev)path.add(n);
        Collections.reverse(path);
        StringBuilder result=new StringBuilder("Пешком · примерно "+Math.round(to.distance)+" м между ближайшими узлами\n");
        if(path.size()>1)result.append("Начальный азимут · ").append(Math.round((from.heading(path.get(1))+360)%360)).append("°\n");
        for(int i=1;i<path.size()-1;i++){
            Node n=path.get(i);
            double delta=(n.heading(path.get(i+1))-path.get(i-1).heading(n)+540)%360-180;
            if(Math.abs(delta)>35)result.append(Math.round(n.distance)).append(" м · ").append(delta>0?"направо":"налево").append('\n');
            if(result.length()>7000){result.append("… часть поворотов скрыта\n");break;}
        }
        return result.append("Источник · © OpenStreetMap contributors, ODbL\nСхема для предварительной оценки. Проверьте доступность проходов на месте.").toString();
    }
}
