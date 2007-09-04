// TradeMaximizer.java
// Created by Chris Okasaki (cokasaki)
// Version 1.2 working
// $LastChangedDate: 2007-09-04 12:44:10 -0400 (Tue, 04 Sep 2007) $
// $LastChangedRevision: 12 $

import java.io.*;
import java.util.*;

public class TradeMaximizer {
  public static void main(String[] args) { new TradeMaximizer().run(); }
  
  final String version = "Version 1.2 working";

  void run() {
    System.out.println("TradeMaximizer " + version);
    
    List< String[] > wantLists = readWantLists();
    if (wantLists == null) return;
    if (options.size() > 0) {
      System.out.print("Options:");
      for (String option : options) System.out.print(" "+option);
      System.out.println();
    }
    System.out.println();

    buildGraph(wantLists);
    if (showErrors && errors.size() > 0) {
      Collections.sort(errors);
      System.out.println("ERRORS:");
      for (String error : errors) System.out.println(error);
      System.out.println();
    }

    long startTime = System.currentTimeMillis();
    graph.freeze();
    graph.removeImpossibleEdges();
    graph.freeze();
    graph.findMatches();
    long stopTime = System.currentTimeMillis();
    displayMatches();

    if (showElapsedTime)
      System.out.println("Elapsed time = " + (stopTime-startTime) + "ms");
  }

  boolean caseSensitive = false;
  boolean requireColons = false;
  boolean requireUsernames = false;
  boolean showErrors = true;
  boolean showRepeats = true;
  boolean showLoops = true;
  boolean showSummary = true;
  boolean showNonTrades = true;
  boolean showStats = true;
  boolean sortByItem = false;
  boolean allowDummies = false;
  boolean showElapsedTime = false;

  static final int NO_PRIORITIES = 0;
  static final int LINEAR_PRIORITIES = 1;
  static final int TRIANGLE_PRIORITIES = 2;
  static final int SQUARE_PRIORITIES = 3;

  int priorityScheme = NO_PRIORITIES;
  int smallStep = 1;
  int bigStep = 9;
  long nonTradeCost = 1000000000L; // 1 billion
  
  //////////////////////////////////////////////////////////////////////
  
  List< String > options = new ArrayList< String >();
  
  List< String[] > readWantLists() {
    try {
      BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
      List< String[] > wantLists = new ArrayList< String[] >();

      for (int lineNumber = 1;;lineNumber++) {
        String line = in.readLine();
        if (line == null) return wantLists;

        line = line.trim();
        if (line.length() == 0) continue; // skip blank link
        if (line.matches("#!.*")) { // declare options
          if (wantLists.size() > 0)
            fatalError("Options (#!...) cannot be declared after first real want list", lineNumber);
          for (String option : line.toUpperCase().substring(2).trim().split("\\s+")) {
            if (option.equals("CASE-SENSITIVE"))
              caseSensitive = true;
            else if (option.equals("REQUIRE-COLONS"))
              requireColons = true;
            else if (option.equals("REQUIRE-USERNAMES"))
              requireUsernames = true;
            else if (option.equals("HIDE-ERRORS"))
              showErrors = false;
            else if (option.equals("HIDE-REPEATS"))
              showRepeats = false;
            else if (option.equals("HIDE-LOOPS"))
              showLoops = false;
            else if (option.equals("HIDE-SUMMARY"))
              showSummary = false;
            else if (option.equals("HIDE-NONTRADES"))
              showNonTrades = false;
            else if (option.equals("HIDE-STATS"))
              showStats = false;
            else if (option.equals("SORT-BY-ITEM"))
              sortByItem = true;
            else if (option.equals("ALLOW-DUMMIES"))
              allowDummies = true;
            else if (option.equals("SHOW-ELAPSED-TIME"))
              showElapsedTime = true;
            else if (option.equals("LINEAR-PRIORITIES"))
              priorityScheme = LINEAR_PRIORITIES;
            else if (option.equals("TRIANGLE-PRIORITIES"))
              priorityScheme = TRIANGLE_PRIORITIES;
            else if (option.equals("SQUARE-PRIORITIES"))
              priorityScheme = SQUARE_PRIORITIES;
            else if (option.startsWith("SMALL-STEP=")) {
              String num = option.substring(11);
              if (!num.matches("\\d+"))
                fatalError("SMALL-STEP argument must be a non-negative integer",lineNumber);
              smallStep = Integer.parseInt(num);
            }
            else if (option.startsWith("BIG-STEP=")) {
              String num = option.substring(9);
              if (!num.matches("\\d+"))
                fatalError("BIG-STEP argument must be a non-negative integer",lineNumber);
              bigStep = Integer.parseInt(num);
            }
            else if (option.startsWith("NONTRADE-COST=")) {
              String num = option.substring(14);
              if (!num.matches("[1-9]\\d*"))
                fatalError("NONTRADE-COST argument must be a positive integer",lineNumber);
              nonTradeCost = Long.parseLong(num);
            }
            else
              fatalError("Unknown option \""+option+"\"",lineNumber);

            options.add(option);
          }
          continue;
        }
        if (line.matches("#.*")) continue; // skip comment line
        if (line.indexOf("#") != -1)
          fatalError("Comments (#...) cannot be used after beginning of line",lineNumber);

        // check parens for user name
        if (line.indexOf("(") == -1 && requireUsernames)
          fatalError("Missing username with REQUIRE-USERNAMES selected",lineNumber);
        if (line.charAt(0) == '(') {
          if (line.lastIndexOf("(") > 0)
            fatalError("Cannot have more than one '(' per line",lineNumber);
          int close = line.indexOf(")");
          if (close == -1)
            fatalError("Missing ')' in username",lineNumber);
          if (close == line.length()-1)
            fatalError("Username cannot appear on a line by itself",lineNumber);
          if (line.lastIndexOf(")") > close)
            fatalError("Cannot have more than one ')' per line",lineNumber);
          if (close == 1)
            fatalError("Cannot have empty parentheses",lineNumber);

          // temporarily replace spaces in username with #'s
          if (line.indexOf(" ") < close) {
            line = line.substring(0,close+1).replaceAll(" ","#")+" "
                    + line.substring(close+1);
          }
        }
        else if (line.indexOf("(") > 0)
          fatalError("Username can only be used at the front of a want list",lineNumber);
        else if (line.indexOf(")") > 0)
          fatalError("Bad ')' on a line that does not have a '('",lineNumber);

          
        // check semicolons
        line = line.replaceAll(";"," ; ");
        int semiPos = line.indexOf(";");
        if (semiPos != -1) {
          if (semiPos < line.indexOf(":"))
            fatalError("Semicolon cannot appear before colon",lineNumber);
          String before = line.substring(0,semiPos).trim();
          if (before.length() == 0 || before.charAt(before.length()-1) == ')')
            fatalError("Semicolon cannot appear before first item on line", lineNumber);
        }
        
        // check and remove colon
        int colonPos = line.indexOf(":");
        if (colonPos != -1) {
          if (line.lastIndexOf(":") != colonPos)
            fatalError("Cannot have more that one colon on a line",lineNumber);
          String header = line.substring(0,colonPos).trim();
          if (!header.matches("(.*\\)\\s+)?[^(\\s)]\\S*"))
            fatalError("Must have exactly one item before a colon (:)",lineNumber);
          line = line.replaceFirst(":"," "); // remove colon
        }
        else if (requireColons) {
          fatalError("Missing colon with REQUIRE-COLONS selected",lineNumber);
        }

        if (!caseSensitive) line = line.toUpperCase();
        wantLists.add(line.trim().split("\\s+"));
      }
    }
    catch(Exception e) {
      fatalError(e.getMessage());
      return null;
    }
  }

  void fatalError(String msg) {
    System.out.println();
    System.out.println("FATAL ERROR: " + msg);
    System.exit(1);
  }
  void fatalError(String msg,int lineNumber) {
    fatalError(msg + " (line " + lineNumber + ")");
  }

  //////////////////////////////////////////////////////////////////////

  Graph graph = new Graph();

  List< String > errors = new ArrayList< String >();

  final long INFINITY = 100000000000000L; // 10^14
  // final long NOTRADE  = 1000000000L; // replaced by nonTradeCost
  final long UNIT     = 1L;

  int ITEMS; // the number of items being traded (including dummy items)
  int DUMMY_ITEMS; // the number of dummy items

  void buildGraph(List< String[] > wantLists) {

    HashMap< String,Integer > unknowns = new HashMap< String,Integer >();
    
    // create the nodes
    for (int i = 0; i < wantLists.size(); i++) {
      String[] list = wantLists.get(i);
      assert list.length > 0;
      String name = list[0];
      String user = null;
      int offset = 0;
      if (name.charAt(0) == '(') {
        user = name.replaceAll("#"," "); // restore spaces in username
        // remove username from list
        list = Arrays.copyOfRange(list,1,list.length);
        wantLists.set(i,list);
        assert list.length > 1;
        name = list[0];
      }
      boolean isDummy = (name.charAt(0) == '%');
      if (isDummy) {
        if (user == null)
          errors.add("**** Dummy item " + name + " declared without a username.");
        else if (!allowDummies)
          errors.add("**** Dummy items not allowed. ("+name+")");
        else {
          name += " for user " + user;
          list[0] = name;
        }
      }
      if (graph.getVertex(name) != null) {
        errors.add("**** Item " + name + " has multiple want lists--ignoring all but first.  (Sometimes the result of an accidental line break in the middle of a want list.)");
        wantLists.set(i, null);
      }
      else {
        ITEMS++;
        if (isDummy) DUMMY_ITEMS++;
        Graph.Vertex vertex = graph.addVertex(name,user,isDummy);
        
        if (!isDummy) width = Math.max(width, show(vertex).length());
      }
    }

    // create the edges
    for (String[] list : wantLists) {
      if (list == null) continue; // skip the duplicate lists
      String fromName = list[0];
      Graph.Vertex fromVertex = graph.getVertex(fromName);

      // add the "no-trade" edge to itself
      graph.addEdge(fromVertex,fromVertex.twin,nonTradeCost);

      long position = 1;
      for (int i = 1; i < list.length; i++) {
        String toName = list[i];
        if (toName.equals(";")) {
          position += bigStep;
          continue;
        }
        if (toName.charAt(0) == '%') {
          if (fromVertex.user == null) {
            errors.add("**** Dummy item " + toName + " used in want list for item " + fromName + ", which does not have a username.");
            continue;
          }

          toName += " for user " + fromVertex.user; 
        }
        Graph.Vertex toVertex = graph.getVertex(toName);
        if (toVertex == null) {
          int occurrences = unknowns.containsKey(toName) ? unknowns.get(toName) : 0;
          unknowns.put(toName,occurrences + 1);
          continue;
        }
        
        toVertex = toVertex.twin; // adjust to the sending vertex
        if (toVertex == fromVertex.twin) {
          errors.add("**** Item " + toName + " appears in its own want list.");
        }
        else if (graph.getEdge(fromVertex,toVertex) != null) {
          if (showRepeats)
            errors.add("**** Item " + toName + " is repeated in want list for " + fromName + ".");
        }
        else if (!toVertex.isDummy &&
                 fromVertex.user != null &&
                 fromVertex.user.equals(toVertex.user)) {
          errors.add("**** Item "+fromVertex.name +" contains item "+toVertex.name+" from the same user ("+fromVertex.user+")");
        }
        else {
          long cost = UNIT;
          switch (priorityScheme) {
            case LINEAR_PRIORITIES:   cost = position; break;
            case TRIANGLE_PRIORITIES: cost = position*(position+1)/2; break;
            case SQUARE_PRIORITIES:   cost = position*position; break;
          }

          // all edges out of a dummy node have the same cost
          if (fromVertex.isDummy) cost = nonTradeCost;

          graph.addEdge(fromVertex,toVertex,cost);

          position += smallStep;
        }
      }
    }

    for (Map.Entry< String,Integer > entry : unknowns.entrySet()) {
      String item = entry.getKey();
      int occurrences = entry.getValue();
      String plural = occurrences == 1 ? "" : "s";
      errors.add("**** Unknown item " + item + " (" + occurrences + " occurrence" + plural + ")");
    }

  } // end buildGraph

  String show(Graph.Vertex vertex) {
    if (vertex.user == null || vertex.isDummy) return vertex.name;
    else if (sortByItem) return vertex.name + " " + vertex.user;
    else return vertex.user + " " + vertex.name;
  }

  //////////////////////////////////////////////////////////////////////
  
  void displayMatches() {
    int numTrades = 0;
    int numGroups = 0;
    int totalCost = 0;
    int sumOfSquares = 0;
    List< Integer > groupSizes = new ArrayList< Integer >();

    List< String > summary = new ArrayList< String >();
    List< String > loops = new ArrayList< String >();

    boolean[] used = new boolean[ITEMS];
    
    for (Graph.Vertex vertex : graph.receivers) {
      if (vertex.used || vertex.isDummy) continue;

      if (vertex.match == vertex.twin) {
        if (showNonTrades) summary.add(pad(show(vertex)) + " does not trade");
      }
      else {
        int groupSize = 0;
        for (Graph.Vertex v = vertex; !v.used; ) {
          groupSize++;
          totalCost += v.matchCost;
          
          v.used = true;
          assert v.match != null;
          Graph.Vertex from = v.match.twin;
          while (from.isDummy) from = from.match.twin;
          Graph.Vertex to = v.twin.match;
          while (to.isDummy) to = to.twin.match;
          loops.add(pad(show(v)) + " receives " + show(from));
          summary.add(pad(show(v)) + " receives " + pad(show(from)) + " and sends to " + show(to));
          v = from;
        }
        numGroups++;
        numTrades += groupSize;
        groupSizes.add(groupSize);
        sumOfSquares += groupSize*groupSize;
        
        loops.add("");
      }
    }

    if (showLoops) {
      System.out.println("TRADE LOOPS (" + numTrades + " total trades):");
      System.out.println();
      for (String item : loops) System.out.println(item);
    }
    
    if (showSummary) {
      Collections.sort(summary);
      System.out.println("ITEM SUMMARY (" + numTrades + " total trades):");
      System.out.println();
      for (String item : summary) System.out.println(item);
      System.out.println();
    }

    
    System.out.println("Num trades  = " + numTrades + " of " + (ITEMS-DUMMY_ITEMS) + " items");
    if (showStats) {
      System.out.println("Total cost  = " + totalCost);
      System.out.println("Num groups  = " + numGroups);
      System.out.print("Group sizes =");
      Collections.sort(groupSizes);
      Collections.reverse(groupSizes);
      for (int groupSize : groupSizes) System.out.print(" " + groupSize);
      System.out.println();
      System.out.println("Sum squares = " + sumOfSquares);
    }
  }

  int width = 1;
  String pad(String name) {
    while (name.length() < width) name += " ";
    return name;
  }

} // end TradeMaximizer
