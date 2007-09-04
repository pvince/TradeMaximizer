import java.util.*;

public class Graph {

  static enum VertexType { RECEIVER, SENDER }
  
  public static class Vertex {
    String name;
    String user;
    boolean isDummy;
    VertexType type;
    
    Vertex(String name, String user, boolean isDummy, VertexType type) {
      this.name = name;
      this.user = user;
      this.isDummy = isDummy;
      this.type = type;
    }

    List<Edge> edges = new ArrayList<Edge>();
    Edge[] EDGES;

    // internal data for graph algorithms
    private long minimumInCost = Long.MAX_VALUE; // only kept in the senders
    Vertex twin;
    private int mark = 0; // used for marking as visited in dfs and dijkstra
    Vertex match = null;
    private Vertex from = null;
    long matchCost = 0;
    private long price = 0;
    private Heap.Entry heapEntry = null;
    private int component = 0;
    boolean used = false;

  }

  public static class Edge {
    Vertex receiver;
    Vertex sender;
    long cost;

    Edge(Vertex receiver,Vertex sender,long cost) {
      assert receiver.type == VertexType.RECEIVER;
      assert sender.type == VertexType.SENDER;
      this.receiver = receiver;
      this.sender = sender;
      this.cost = cost;
    }
    
    private Edge() {} // hide default constructor
  }
  
  public Vertex getVertex(String name) {
    // returns null if name is undefined
    return nameMap.get(name);
  }
  
  public Vertex addVertex(String name,String user,boolean isDummy) {
    assert getVertex(name) == null;
    Vertex receiver = new Vertex(name,user,isDummy,VertexType.RECEIVER);
    receivers.add(receiver);
    nameMap.put(name,receiver);
    
    Vertex sender = new Vertex(name+" sender",user,isDummy,VertexType.SENDER);
    senders.add(sender);
    receiver.twin = sender;
    sender.twin = receiver;

    return receiver;
  }

  public Edge addEdge(Vertex receiver,Vertex sender,long cost) {
    Edge edge = new Edge(receiver,sender,cost);
    receiver.edges.add(edge);
    sender.edges.add(edge);
    sender.minimumInCost = Math.min(cost,sender.minimumInCost);
    return edge;
  }

  public Edge getEdge(Vertex receiver,Vertex sender) {
    for (Edge edge : receiver.edges) {
      if (edge.sender == sender) return edge;
    }
    return null;
  }

  void freeze() {
    RECEIVERS = receivers.toArray(new Vertex[0]);
    SENDERS = senders.toArray(new Vertex[0]);
    Edge[] tmp = new Edge[0];
    for (Vertex v : RECEIVERS) v.EDGES = v.edges.toArray(tmp);
    for (Vertex v : SENDERS) v.EDGES = v.edges.toArray(tmp);
  }

  List<Vertex> receivers = new ArrayList<Vertex>();
  List<Vertex> senders   = new ArrayList<Vertex>();
  Vertex[] RECEIVERS;
  Vertex[] SENDERS;

  private HashMap<String,Vertex> nameMap = new HashMap<String,Vertex>();

  void print() {
    for (Vertex v : receivers) {
      System.out.print(v.name + " :");
      for (Edge e : v.edges) {
        if (e.sender != e.receiver.twin)
          System.out.print(" " + e.sender.name);
      }
      System.out.println();
    }
  }

  private int timestamp = 0;
  private void advanceTimestamp() { timestamp++; }
  private int component = 0;

  private List<Vertex> finished = new ArrayList<Vertex>(receivers.size());

  void visitReceivers(Vertex receiver) {
    assert receiver.type == VertexType.RECEIVER;
    receiver.mark = timestamp;
    for (Edge edge : receiver.edges) {
      Vertex v = edge.sender.twin;
      if (v.mark != timestamp) visitReceivers(v);
    }
    finished.add(receiver.twin);
  }
  void visitSenders(Vertex sender) {
    assert sender.type == VertexType.SENDER;
    sender.mark = timestamp;
    for (Edge edge : sender.edges) {
      Vertex v = edge.receiver.twin;
      if (v.mark != timestamp) visitSenders(v);
    }
    sender.component = sender.twin.component = component;
  }

  void removeImpossibleEdges() {
    advanceTimestamp();

    // run strongly connected components and label all the components
    for (Vertex v : receivers)
      if (v.mark != timestamp) visitReceivers(v);
    Collections.reverse(finished);
    for (Vertex v : finished) {
      if (v.mark != timestamp) {
        component++;
        visitSenders(v);
      }
    }
    
    // now remove all edges between two different components
    for (Vertex v : receivers) {
      List<Edge> edges = new ArrayList<Edge>(v.edges.size());
      for (Edge edge : v.edges)
        if (edge.receiver.component == edge.sender.component)
          edges.add(edge);
      v.edges = edges;
//      for (Iterator<Edge> iter = v.edges.iterator(); iter.hasNext(); ) {
//        Edge edge = iter.next();
//        if (edge.receiver.component != edge.sender.component)
//          iter.remove();
//      }
    }
    for (Vertex v : senders) {
      List<Edge> edges = new ArrayList<Edge>(v.edges.size());
      for (Edge edge : v.edges)
        if (edge.receiver.component == edge.sender.component)
          edges.add(edge);
      v.edges = edges;
//      for (Iterator<Edge> iter = v.edges.iterator(); iter.hasNext(); ) {
//        Edge edge = iter.next();
//        if (edge.receiver.component != edge.sender.component)
//          iter.remove();
//      }
      v.minimumInCost = Long.MAX_VALUE;
      for (Edge edge : v.edges)
        v.minimumInCost = Math.min(edge.cost,v.minimumInCost);
    }
  }

  Vertex sinkFrom;
  long sinkCost;

  static final long INFINITY = 100000000000000L; // 10^14

  void dijkstra() {
    sinkFrom = null;
    sinkCost = Long.MAX_VALUE;
    
    Heap heap = new Heap();
    for (Vertex v : senders) {
      v.from = null;
      v.heapEntry = heap.insert(v, INFINITY);
    }
    for (Vertex v : RECEIVERS) {
      v.from = null;
      long cost = v.match == null ? 0 : INFINITY;
      v.heapEntry = heap.insert(v, cost);
    }

    while (!heap.isEmpty()) {
      Heap.Entry minEntry = heap.extractMin();
      Vertex vertex = minEntry.vertex();
      long cost = minEntry.cost();
      if (cost == INFINITY) break; // everything left is unreachable
      if (vertex.type == VertexType.RECEIVER) {
        for (Edge e : vertex.EDGES) {
          Vertex other = e.sender;
          if (other == vertex.match) continue;
          long c = vertex.price + e.cost - other.price;
          if (c < 0) System.out.println("NEG: v="+vertex.name+"/"+vertex.price+" e="+e.cost+" s="+other.name+"/"+other.price);
          assert c >= 0;
          if (cost + c < other.heapEntry.cost()) {
            other.heapEntry.decreaseCost(cost + c);
            other.from = vertex;
          }
        }
      }
      else if (vertex.match == null) { // unmatched sender
        if (cost < sinkCost) {
          sinkFrom = vertex;
          sinkCost = cost;
        }
      }
      else { // matched sender
        Vertex other = vertex.match;
        long c = vertex.price - other.matchCost - other.price;
          if (c < 0) System.out.println("NEG: v="+vertex.name+"/"+vertex.price+" mc="+other.matchCost+" s="+other.name+"/"+other.price);
        assert c >= 0;
        if (cost + c < other.heapEntry.cost()) {
          other.heapEntry.decreaseCost(cost + c);
          other.from = vertex;
        }
      }
    }
  } // end dijkstra

  void findMatches() {
    freeze();
    
    for (Vertex v : RECEIVERS) {
      v.match = null;
      v.price = 0;
    }
    for (Vertex v : SENDERS) {
      v.match = null;
      v.price = v.minimumInCost;
    }

    for (int round = 0; round < receivers.size(); round++) {
      dijkstra();

      // update the matching
      Vertex sender = sinkFrom;
      assert sender != null;
      while (sender != null) {
        Vertex receiver = sender.from;

        // unlink sender and receiver from current matches
        if (sender.match != null) sender.match.match = null;
        if (receiver.match != null) receiver.match.match = null;

        sender.match = receiver;
        receiver.match = sender;

        // update matchCost
        for (Edge e : receiver.EDGES) {
          if (e.sender == sender) {
            receiver.matchCost = e.cost;
            break;
          }
        }

        sender = receiver.from;
      }

      // update the prices
      for (Vertex v : RECEIVERS) v.price += v.heapEntry.cost();
      for (Vertex v : SENDERS)   v.price += v.heapEntry.cost();
    }
  } // end findMatches
  
} // end Graph
