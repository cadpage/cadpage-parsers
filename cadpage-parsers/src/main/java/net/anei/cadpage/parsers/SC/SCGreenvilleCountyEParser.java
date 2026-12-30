package net.anei.cadpage.parsers.SC;

import net.anei.cadpage.parsers.CodeSet;
import net.anei.cadpage.parsers.MsgInfo.Data;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.FieldProgramParser;

public class SCGreenvilleCountyEParser extends FieldProgramParser {

  public SCGreenvilleCountyEParser() {
    super(SCGreenvilleCountyParser.CITY_LIST, "GREENVILLE COUNTY", "SC",
          "CALL ADDR CITY? X? APT_PLACE! INFO/N+? ( ID ( PRI X UNIT CH | CH? UNIT GPS1/d GPS2/d ) | PRI ID ( X | EMPTY | ) UNIT? CH ) EMPTY END");
    setupCallList(CALL_LIST);
    setupMultiWordStreets(MWORD_STREET_LIST);
    removeWords("GATEWAY", "PLACE", "ROAD");
    setupProtectedNames("LOOK OFF");
  }

  @Override
  public String getFilter() {
    return "InformCADPaging@Greenvillecounty.org,@whfd.org";
  }

  @Override
  public int getMapFlags() {
    return MAP_FLG_PREFER_GPS;
  }

  private static final Pattern NEW_CALL_PTN = Pattern.compile("\\*{3}New Call\\*{3}(.*) (ZTP_.*)");
  private static final Pattern INCIDENT_TYPE_PTN = Pattern.compile("Incident Type: *(.*)Location: *(.*) (\\S+) City Fire UNIT\\(S\\) ASSIGNED: *(\\S+) CHANNEL: *(.*)");
  private static final Pattern ADDR_CITY_PTN = Pattern.compile("(.*?)(?:\\(C\\)|,) *(.*)");
  private static final Pattern MISSING_BLANK_PTN = Pattern.compile("(?<=Mutual Aid/Assist Outside Agen|Motor Vehicle Collision/Injury|Struct Fire Resi Single Family|Vehicle Fire Comm/Box/Mot Home)(?! )");
  private static final Pattern INFO_DELIM_PTN = Pattern.compile("(?: |(?<=[;~]))\\[\\d+\\] ");
  private static final Pattern TIME_FLD_PTN = Pattern.compile(";\\d\\d:\\d\\d:\\d\\d;");
  private static final Pattern CITY_DASH_PTN = Pattern.compile("(?<=[A-Z])-(?= )");
  private static final Pattern APT_PTN = Pattern.compile("[A-Z]?\\d{1,5}[A-Z]?|[A-Z]");
  private static final Pattern ADDR_MARK_PTN = Pattern.compile("\\(A\\)|\\*{3,}");

  @Override
  protected boolean parseMsg(String body, Data data) {

    // Rule out some other alert formats
    if (body.startsWith("CAD:")) return false;
    if (body.startsWith("LOC:")) return false;

    Matcher match = NEW_CALL_PTN.matcher(body);
    if (match.matches()) {
      setFieldList("ADDR CALL");
      parseAddress(match.group(1).trim(), data);
      data.strCall = match.group(2);
      return true;
    }

    match = INCIDENT_TYPE_PTN.matcher(body);
    if (match.matches()) {
      setFieldList("CALL ADDR APT CITY MAP UNIT CH");
      data.strCall = match.group(1).trim();
      String addr = match.group(2).trim();
      data.strMap = match.group(3);
      data.strUnit = match.group(4);
      data.strChannel = match.group(5).trim();

      match = ADDR_CITY_PTN.matcher(addr);
      if (match.matches()) {
        parseAddress(match.group(1).trim(), data);
        data.strCity = match.group(2).trim();
      } else {
        parseAddress(StartType.START_ADDR, FLAG_ANCHOR_END, addr, data);
      }
      return true;
    }

    body = stripFieldStart(body, "*");
    body = body.replace(" GREER` ", " GREER ");

    String comment = "";
    if (body.startsWith("Comment:")) {
      int pt = body.indexOf('~', 8);
      if (pt < 0) return false;
      pt = body.lastIndexOf(',', pt-1);
      if (pt < 0) return false;
      comment = body.substring(8, pt).trim();
      body = body.substring(pt+1).trim();
    }

    boolean good = false;
    String extra = null;
    match = INFO_DELIM_PTN.matcher(body);
    if (match.find()) {
      good = true;
      char ch = body.charAt(match.start()-1);
      if ( ch != ';' && ch != '~') {
        extra = body.substring(match.end()).trim();
        body = body.substring(0, match.start());
        if (body.endsWith(" ") || body.contains("   ")) return false;
      }
    }

    if (body.contains("~")) {
      if (!parseFields(body.split("~", -1), data)) return false;
      good = true;
    }

    else if (body.contains(";")) {

      // Reject NCPolkCounty alerts
      if (TIME_FLD_PTN.matcher(body).find()) return false;

      if (!parseFields(body.split(";", -1), data)) return false;
      good = true;
    }


    else {

      if (body.contains("\n")) return false;
      body = MISSING_BLANK_PTN.matcher(body).replaceFirst(" ");

      setFieldList("CALL ADDR APT CITY ALERT PLACE INFO GPS");
      body = stripLeadAlert(body, data);
      int pt = body.indexOf("Struct Fire");
      if (pt > 0) {
        data.strSupp = body.substring(0,pt).trim();
        body = body.substring(pt);
      }
      pt = body.indexOf("(C)");
      if (pt >= 0) {
        good = true;
        String cityPlace = body.substring(pt+3).trim();
        body = body.substring(0, pt).trim();
        match = ADDR_MARK_PTN.matcher(body);
        if (match.find()) {
          data.strCall = body.substring(0,match.start()).trim();
          parseAddress(body.substring(match.end()).trim(), data);
        } else {
          parseCallAndAddress(FLAG_IGNORE_AT | FLAG_START_FLD_NO_DELIM | FLAG_NO_CITY | FLAG_ANCHOR_END, body, data);
        }
        cityPlace = CITY_DASH_PTN.matcher(cityPlace).replaceFirst("");
        parseAddress(StartType.START_ADDR, FLAG_ONLY_CITY, cityPlace, data);
        data.strPlace = stripLeadAlert(getLeft(), data);
      } else {
        match = ADDR_MARK_PTN.matcher(body);
        if (match.find()) {
          data.strCall = body.substring(0,match.start()).trim();
          body = body.substring(match.end()).trim();
          parseAddress(StartType.START_ADDR, FLAG_IGNORE_AT, body, data);
        } else {
          parseCallAndAddress(FLAG_START_FLD_REQ | FLAG_START_FLD_NO_DELIM | FLAG_IGNORE_AT, body, data);
          if (data.strCall.endsWith(":")) return false;
        }
        data.strPlace = stripLeadAlert(getLeft(), data);
        if (!data.strAddress.isEmpty() && !data.strCity.isEmpty()) good = true;
      }

      if (APT_PTN.matcher(data.strPlace).matches()) {
        data.strApt = append(data.strApt, "-", data.strPlace);
        data.strPlace = "";
      }
    }

    if (extra != null) {
      parseInfo(extra, data);
    }

    data.strSupp = append(comment, "\n", data.strSupp);
    return good;
  }

  private static final Pattern LEAD_ALERT_PTN = Pattern.compile("(\\*+[A-Z]+\\*+(?:[A-Z]+\\*+)?|ATU ON STANDBY|CALL CANCELLED.|ALL RESPONDING UNITS USE OPS ?\\d+|TAKE (?:ALL )?TRAFFIC TO (?:OPS ?\\d+|TAC \\d+ ZONE \\d+ CHAN \\d+)) *(.*)", Pattern.CASE_INSENSITIVE);

  private String stripLeadAlert(String field, Data data) {
    Matcher match = LEAD_ALERT_PTN.matcher(field);
    if (match.matches()) {
      data.strAlert = match.group(1);
      field = match.group(2);
    }
    return field;
  }

  private static final Pattern LEAD_CALL_PTN = Pattern.compile("[ /_A-Za-z]+_[A-E](?:[1-7]|\\b)(?:-[GM])?");

  private void parseCallAndAddress(int flags, String field, Data data) {
    StartType st = StartType.START_CALL;
    Matcher match = LEAD_CALL_PTN.matcher(field);
    if (match.lookingAt()) {
      st = StartType.START_ADDR;
      data.strCall = match.group();
      field = field.substring(match.end()).trim();
    }
    parseAddress(st, flags, field, data);
  }

  @Override
  public boolean checkCall(String call) {
    return LEAD_CALL_PTN.matcher(call).matches();
  }

  private static final Pattern GPS_PTN = Pattern.compile("\\d{8}|");

  @Override
  public Field getField(String name) {
    if (name.equals("CITY")) return new MyCityField();
    if (name.equals("X")) return new MyCrossField();
    if (name.equals("APT_PLACE")) return new MyAptPlaceField();
    if (name.equals("ID")) return new IdField("(?:\\d{6}|[A-Z]{2}\\d{2})-\\d{6}|\\d{4}-\\d{6}", true);
    if (name.equals("PRI")) return new PriorityField("(?:Non-)?Emergency|Routine|Self Initiated|Special Assignment|Traffic Stop|(?:Alpha|Bravo|Charlie|Delta|Echo)-[AB]LS|Combo \\d", true);
    if (name.equals("CH")) return new ChannelField("(?:FD |GV )?(?:ADMIN|OPS|NORTH|CENTRAL|SOUTH) *\\d+(?:-[A-Z]+)?|[A-Z]+ DISP|FIRE \\d|MED \\d|FFDIS|GV FIRE ROAM|BELMONT FIRE MAJOR|", true);
    if (name.equals("UNIT")) return new UnitField("[A-Z]{1,4}\\d{1,3}[A-Z]?|ERTRESC|GreenpondFD|", true);
    if (name.equals("INFO")) return new MyInfoField();
    if (name.equals("GPS1")) return new GPSField(1, GPS_PTN, true);
    if (name.equals("GPS2")) return new GPSField(2, GPS_PTN, true);
    return super.getField(name);
  }

  private class MyCityField extends CityField {
    @Override
    public boolean checkParse(String field, Data data) {
      if (field.isEmpty()) return false;
      field = stripFieldStart(field, "(C)");
      return super.checkParse(field, data);
    }

    @Override
    public void parse(String field, Data data) {
      if (!checkParse(field, data)) abort();
    }
  }

  private class MyCrossField extends CrossField {
    @Override
    public boolean canFail() {
      return true;
    }

    @Override
    public boolean checkParse(String field, Data data) {
      if (field.startsWith("[")) return false;
      if (!field.contains("/")) return false;
      field = stripFieldStart(field, "/");
      field = stripFieldEnd(field, "/");
      super.parse(field, data);
      return true;
    }

    @Override
    public void parse(String field, Data data) {
      if (field.isEmpty()) return;
      if (!checkParse(field, data)) abort();
    }
  }



  private class MyAptPlaceField extends Field {
    @Override
    public void parse(String field, Data data) {
      field = stripLeadAlert(field, data);
      if (APT_PTN.matcher(field).matches()) {
        data.strApt = append(data.strApt, "-", field);
      }  else {
        data.strPlace = append(data.strPlace, " - ", field);
      }
    }

    @Override
    public String getFieldNames() {
      return "ALERT APT PLACE";
    }
  }

  private class MyInfoField extends InfoField {
    @Override
    public void parse(String field, Data data) {
      parseInfo(field, data);
    }

    @Override
    public String getFieldNames() {
      return "GPS INFO";
    }
  }

  private static final Pattern TRAIL_INFO_DATA = Pattern.compile("[, ]*((?:Non-)?Emergency|Routine|Self Initiated|Traffic Stop|(?:Alpha|Bravo|Charlie|Delta|Echo)-[AB]LS|Combo \\d) +(\\d{4,8}-\\d{6})(?: +(.*?))?$");
  private static final Pattern UNIT_X_PTN = Pattern.compile("((?: *\\b[A-Z]+\\d+\\b)+) *(.*)");
  private static final Pattern INFO_BRK_PTN = Pattern.compile("\\[1?\\d\\]");
  private static final Pattern INFO_GPS_PTN = Pattern.compile(".*\\bLAT: ([-+]?\\d{2,3}\\.\\d{6,}) LON: ([-+]?\\d{2,3}\\.\\d{6,})\\b.*");
  private static final Pattern INFO_JUNK_PTN = Pattern.compile("\\*+ADD'L Wireless Info : .*|Automatic Case Number\\(s\\) issued for Incident #.*|\\*+Class of Seri?vi?ce.*");

  private void parseInfo(String extra, Data data) {

    Matcher match = TRAIL_INFO_DATA.matcher(extra);
    if (match.find()) {
      extra = extra.substring(0, match.start());
      data.strPriority = getOptGroup(match.group(1));
      data.strCallId = match.group(2);
      String cross = getOptGroup(match.group(3));
      match = UNIT_X_PTN.matcher(cross);
      if (match.matches()) {
        data.strUnit = match.group(1).replace(' ', ',');
        cross = match.group(2);
      }
      data.strCross = cross;
    }

    for (String part : INFO_BRK_PTN.split(extra)) {
      part = part.trim();
      part = stripFieldEnd(part, ",");
      part = stripFieldEnd(part, "[Shared]");

      match = INFO_GPS_PTN.matcher(part);
      if (match.matches()) {
        setGPSLoc(match.group(1)+','+match.group(2), data);
        continue;
      }

      if (INFO_JUNK_PTN.matcher(part).matches()) continue;

      data.strSupp = append(data.strSupp, "\n", part);
    }
  }

  @Override
  public String getProgram() {
    return super.getProgram() + " PRI? ID? UNIT? CH? X? GPS? INFO";
  }

  private static final String[] MWORD_STREET_LIST = new String[]{
      "ABELIA MEADOWS",
      "ABNER CREEK",
      "ADAMS CREEK",
      "ADAMS LAKE",
      "ADAMS MILL",
      "AIKEN CHAPEL",
      "ALAN KENT",
      "ALLENDALE ABBEY",
      "ALTA VISTA",
      "ALTAMONT FOREST",
      "ALYSSA LANDING",
      "AMERICAN LEGION",
      "ANDERSON MILL",
      "ANDERSON RIDGE",
      "ANSEL SCHOOL",
      "ANSLEY CROSSING",
      "ANTIOCH BRANCH",
      "ANTIOCH CHURCH",
      "APPLE JACK",
      "ARBOR CREST",
      "ARBOR WOODS",
      "ARDMORE SPRINGS",
      "ARNOLD MILL",
      "ARROW HEAD",
      "ASHBY CROSS",
      "ASHBY GROVE",
      "ASHETON COMMONS",
      "ASHETON LAKES",
      "ASHMORE BRIDGE",
      "ASSEMBLY VIEW",
      "AUGUSTA ARBOR",
      "AUTUMN HILL",
      "AUTUMN LEAF",
      "AVALON CHASE",
      "AWANITA CAMP",
      "BABBLING CREEK",
      "BABE WOOD",
      "BAILEY CREEK",
      "BAILEY FALLS",
      "BAILEY MILL",
      "BALD ROCK",
      "BALENTINE LAKE",
      "BALL CREEK",
      "BAMBER GREEN",
      "BANKING WAY",
      "BARN SWALLOW",
      "BARNETT VALLEY",
      "BARRED OWL",
      "BASS COVE",
      "BATES BRIDGE",
      "BATES CROSSING",
      "BATES VIEW",
      "BAY HILL",
      "BAY POINT",
      "BEASON FARM",
      "BEAUMONT CREEK",
      "BEAVER BRANCH",
      "BEAVER CREEK",
      "BEAVER DAM",
      "BEAVER RUN",
      "BECKY DON",
      "BECKY GIBSON",
      "BEE TREE",
      "BEECH CLIFF",
      "BEECH SPRINGS",
      "BELGIAN BLUE",
      "BELLA CITTA",
      "BELLE MEADE",
      "BELLE TERRE",
      "BELLS CREEK",
      "BELUE CEMETERY",
      "BELUE MILL",
      "BELVUE SCHOOL",
      "BEN HAMBY",
      "BENDING BRANCH",
      "BENNETTS BRIDGE",
      "BENT BRIDGE",
      "BENT CREEK",
      "BENT TWIG",
      "BEREA FOREST",
      "BEREA MIDDLE SCHOOL",
      "BERRY GLEN",
      "BERRY MILL",
      "BERRY PINE",
      "BETHUEL CHURCH",
      "BIG FOOT",
      "BIG OAK",
      "BILL TIMMONS",
      "BISON BRIDGE",
      "BLACK HAWK",
      "BLACK KNOB",
      "BLACKBERRY VALLEY",
      "BLAZING STAR",
      "BLUE BONNET",
      "BLUE LAKE",
      "BLUE RIDGE",
      "BLUE VIEW",
      "BLUE WALL",
      "BLUE WATER",
      "BLYTHE SHOALS",
      "BOB WHITE",
      "BOILING SPRINGS",
      "BON AIR",
      "BONNIE WOODS",
      "BOULDER CREST",
      "BRANDI STARR",
      "BRIDGE VIEW",
      "BRIDLE PATH",
      "BRIGHT MORNING",
      "BRISTLE FERN",
      "BROAD VISTA",
      "BROADMAR FARMS",
      "BROCKMAN HILL",
      "BROCKMAN MCCLIMON",
      "BROKEN ARROW",
      "BROKEN PAST",
      "BROKEN PINE",
      "BROOK GLENN",
      "BROOK LAUREL",
      "BROOKE ANN",
      "BROOKE LEE",
      "BROOKS POINTE",
      "BROOKWOOD POINT",
      "BROWN DEER",
      "BRUCE FARM",
      "BRUSHY CREEK",
      "BUBBLING CREEK",
      "BUCHANAN RIDGE",
      "BUNKER HILL",
      "BUR OAK",
      "BURGESS SCHOOL",
      "BURL HOLLOW",
      "BURNETT DUNCAN",
      "BURNING BUSH",
      "BURNT NORTON",
      "BUTLER SPRINGS",
      "CAESARS HEAD",
      "CALIBER RIDGE",
      "CALLAHAN MOUNTAIN",
      "CAMP CREEK",
      "CAMP WABAK",
      "CAMPBELL COVERED BRIDGE",
      "CAMPBELL LAKE",
      "CAMPBELL MILL",
      "CANNIE CLARK",
      "CANYON CREST",
      "CARDINAL CREEK",
      "CARL KOHRT",
      "CARRIAGE PARK",
      "CARSONS POND",
      "CARTER RUN",
      "CARTERS CREEK",
      "CARTERS GREEN",
      "CASEY LEE",
      "CASTLE TOP",
      "CCC CAMP",
      "CEDAR BLUFF",
      "CEDAR CLIFF",
      "CEDAR CREEK",
      "CEDAR FALLS",
      "CEDAR GLENN",
      "CEDAR GROVE",
      "CEDAR LANE",
      "CEDAR PINES",
      "CEDAR SUMMIT",
      "CHANDLER CREEK",
      "CHANDLER LAKE",
      "CHAPEL HILL",
      "CHAPMAN GROVE",
      "CHARING CROSS",
      "CHARTER OAK",
      "CHASTAIN HILL",
      "CHEROKEE VALLEY",
      "CHERRY BLOSSOM",
      "CHERRY COVE",
      "CHERRYDALE ALUMNI",
      "CHESTNUT MOUNTAIN",
      "CHESTNUT POND",
      "CHESTNUT RIDGE",
      "CHESTNUT WOODS",
      "CHICK SPRINGS",
      "CHRIST ROCK CAMP",
      "CHRISTMAS TREE",
      "CHURCH OF GOD",
      "CLARE BANK",
      "CLAY THORN",
      "CLEAR SPRINGS",
      "CLIFF RIDGE",
      "CLIMBING ROSE",
      "CLUB CART",
      "CLUB FOREST",
      "CLUB TERRACE",
      "CLUB VIEW",
      "COACH HILL",
      "COAL PIT",
      "COG HILL",
      "COLD BRANCH",
      "COLEMAN PARK",
      "COLLINS MILLS",
      "COMMERCIAL AUGUSTA",
      "CONESTEE LAKE",
      "CONNECTOR PARK",
      "CONNORS CREEK",
      "COOL CREEK",
      "COOL MEADOW",
      "COOL RIVER",
      "COOL SPRINGS CHURCH",
      "COOLEY BRIDGE",
      "COTTAGE CREEK",
      "COTTON BAY",
      "COTTON HILL",
      "COUNTRY CLUB",
      "COUNTRY COVE",
      "COUNTRY CREEK",
      "COUNTRY MIST",
      "COUNTRY WALK",
      "COVE HARBOR",
      "COX HAWKINS",
      "COX RIDGE",
      "COX WORTH",
      "CRAG RIVER",
      "CRAIGO CREEK",
      "CRAWFORD GLEN",
      "CREPE MYRTLE",
      "CRESCENT PARK",
      "CRESCENT RIDGE",
      "CRESTWOOD FOREST",
      "CRIMSON GLORY",
      "CRIPPLE CREEK",
      "CROOKED CREEK",
      "CROSS HILL",
      "CROSS PARK",
      "CROWN CREEK",
      "CROWN EMPIRE",
      "CROWN RIDGE",
      "CROWNED EAGLE",
      "CRYSTAL FALLS",
      "CUNNINGHAM POINT",
      "CUT THROUGH",
      "CYPRESS COVE",
      "DAISY HILL",
      "DAN HALEY",
      "DAVE GARRETT",
      "DE KALB",
      "DEAN CRAIN",
      "DEAN WILLIAMS",
      "DEAN WOODS",
      "DEER RUN",
      "DEER THICKET",
      "DEL NORTE",
      "DENNIS WALDROP",
      "DEVILS FORK",
      "DEWY MEADOWS",
      "DIVIDING WATER",
      "DOINA CREEK",
      "DOLCE VITA",
      "DRIFT AWAY",
      "DRY POCKET",
      "DUCK POND",
      "DUFFS MOUNTAIN",
      "DUG HILL",
      "DUNCAN CHAPEL",
      "DUNCAN CREEK",
      "DUNHAM BRIDGE",
      "DUNKLIN BRIDGE",
      "DURBIN CREEK",
      "DUSTY OAK",
      "DUSTY PINE",
      "DYLAN OAKS",
      "EAGLE CREEK",
      "EAGLE RIDGE",
      "EAGLE ROCK",
      "EAGLES CREST",
      "EASLEY BRIDGE",
      "EASTON MEADOW",
      "EBENEZER CHURCH",
      "EDWARDS LAKE",
      "EDWARDS MILL",
      "EL CENTRO",
      "ELIZABETH SARAH",
      "ELLEN THOMPSON",
      "ELLEN WOODSIDE",
      "ELLICOTT HILL",
      "ELLS COUNTRY",
      "ELSTAR LOOP",
      "EMERALD HILL",
      "ENCLAVE PARIS",
      "ENOREE FARM",
      "ESTES PLANT",
      "EUROPEAN PLUM",
      "EXECUTIVE CENTER",
      "FAIR CREEK",
      "FAIR ISLE",
      "FAIRVIEW CHURCH",
      "FALL CREEK",
      "FALLOUT SHELTER",
      "FARM DELL",
      "FARRELL KIRK",
      "FARRS BRIDGE",
      "FATE DILL",
      "FAWN CREEK",
      "FAWN HILL",
      "FEWS BRIDGE",
      "FEWS CHAPEL",
      "FIRE PINK",
      "FISHING RUN",
      "FIVE FORK PLAZA",
      "FIVE FORKS",
      "FLAT ROCK",
      "FLAT TAIL",
      "FLINTROCK KNOB",
      "FLORAL WOOD",
      "FLUOR DANIEL",
      "FOGGY CUT",
      "FOOT HILLS",
      "FOREST EDGE",
      "FOREST LAKE",
      "FORK SHOALS CHURCH",
      "FORK SHOALS",
      "FORKED OAK",
      "FORKSVILLE CHURCH",
      "FORREST HAVEN",
      "FOUNTAIN GRASS",
      "FOUR OAK",
      "FOX BROOK",
      "FOX CREEK",
      "FOX FARM",
      "FOX HOLLOW",
      "FOX RIDGE",
      "FRANCIS MARION",
      "FREEMAN BRIDGE",
      "FRONT PORCH",
      "FROST FLOWER",
      "FURMAN HALL",
      "FURMAN LAKE",
      "FURMAN MALL",
      "FURMAN VIEW",
      "GAP CREEK",
      "GARDEN GATE",
      "GARDEN MARKET",
      "GARDEN SPRING",
      "GARY ARMSTRONG",
      "GATEWAY ACCESS",
      "GELDING BROOK",
      "GENTLE SLOPES",
      "GEORGIA BELLE",
      "GIBBS SHOALS",
      "GIBSON OAKS",
      "GILDER CREEK",
      "GINGER GOLD",
      "GLASSY FALLS",
      "GLASSY MOUNTAIN FARMS",
      "GLASSY MOUNTAIN",
      "GLASSY MOUNTAINN",
      "GLASSY RIDGE",
      "GLEN BURNIE",
      "GLEN MARTIN",
      "GLEN SPRINGS",
      "GLENN OAKS",
      "GLENS CHOICE",
      "GLOBAL COMMERCE",
      "GLOUCESTER FERRY",
      "GOLDEN AMBER",
      "GOLDEN APPLE",
      "GOLDEN BEAR",
      "GOLDEN GROVE",
      "GOLDEN LEAF",
      "GOLDEN PINE",
      "GOLDEN STRIP",
      "GOOD TAYLOR",
      "GOODWIN BRIDGE",
      "GOODWIN FARMS",
      "GOSNELL FARMER",
      "GOWENSVILLE CHURCH",
      "GRACEFUL SEDGE",
      "GRAY FOX",
      "GRAY KINGBIRD",
      "GREAT GLEN",
      "GREEN BANK",
      "GREEN FERN",
      "GREEN HERON",
      "GREEN LEAF",
      "GREEN VALLEY",
      "GREENHILL FARM",
      "GREER TOWN",
      "GREY HAWK",
      "GREY STONE",
      "GRIFFIN MILL",
      "GROCE MEADOW",
      "GROUSE RIDGE",
      "GROVE CREEK",
      "GROVE PARK",
      "GROVE RESERVE",
      "GSP LOGISTICS",
      "GUM SPRINGS CHURCH",
      "GUM SPRINGS",
      "HALF MILE",
      "HALLMARK MANOR",
      "HALTON VILLAGE",
      "HAMMETT BRIDGE",
      "HARDY LAKE",
      "HARRISON BRIDGE",
      "HART CUT",
      "HARTWOOD LAKE",
      "HATCHER CREEK",
      "HAWK KNOB",
      "HAWK NEST",
      "HAWK SPRINGS",
      "HAWK VALLEY",
      "HAWKINS CREEK",
      "HAWKINS HILL",
      "HAWKS GROVE",
      "HAWTHORNE PARK",
      "HAYES HIDEAWAY",
      "HEARTHSTONE RIDGE",
      "HENRY HAGOOD",
      "HERITAGE CLUB",
      "HERITAGE WOODS",
      "HIDDEN CORNER",
      "HIDDEN GLORY",
      "HIDDEN HILLS",
      "HIDDEN LAKE",
      "HIDDEN PARK",
      "HIDDEN SPRINGS",
      "HIGH CREST",
      "HIGH HAT",
      "HIGH PEAK",
      "HIGH TECH",
      "HILLSIDE CHURCH",
      "HITCHING POST",
      "HOGBACK MOUNTAIN",
      "HOKE SMITH",
      "HOLIDAY DAM",
      "HOLLIE BUSH",
      "HOLLY HILL",
      "HOLLY SPRINGS",
      "HOMES POND",
      "HUFF CREEK",
      "HUGH SMITH",
      "HUNTERS HILL",
      "HUNTERS LANDING",
      "HUNTING COUNTRY",
      "HUNTS BRIDGE",
      "HWY 25",
      "INDIAN PIPE",
      "INDIAN RIDGE",
      "INDIAN SPRINGS",
      "IRISH OAKS",
      "IRISH ROSE",
      "IVY GLEN",
      "IVY LOG",
      "IVY WOODS",
      "J VERNE SMITH",
      "J WALTER MOON",
      "JACKSON GROVE",
      "JADE TREE",
      "JAKE SNAKE",
      "JAMES WALKER",
      "JAMISON MILL",
      "JENKINS BRIDGE",
      "JENKINS FARM",
      "JENNINGS MILL",
      "JOE LEONARD",
      "JOHN SUDDETH",
      "JOHN THOMAS",
      "JONES GAP",
      "JONES KELLEY",
      "JONES MILL",
      "JONES PEAK",
      "JORDAN CREST",
      "JORDAN EBENEZER",
      "JORDAN POND",
      "JOSEPH FLETCHER",
      "JUBILEE CHURCH",
      "JUG FACTORY",
      "JUNIPER VALLEY",
      "KARSTEN CREEK",
      "KEELER BRIDGE",
      "KEELER MILL",
      "KELSEY GLEN",
      "KENTON FINCH",
      "KENTUCKY DERBY",
      "KERMIT WATSON",
      "KERSEY GALE",
      "KEY HOLLOW",
      "KILGORE FARMS",
      "KINGS MOUNTAIN",
      "KIRBY GREEN",
      "KITTY HAWK",
      "KNIGHTS SPUR",
      "KNOB CREEK",
      "KNOB HILL",
      "LA PLATA",
      "LA ROSA",
      "LAKE CIRCLE",
      "LAKE CUNNINGHAM",
      "LAKE FAIRFIELD",
      "LAKE FARM",
      "LAKE HARBOR",
      "LAKE HILLS",
      "LAKE LENNOX",
      "LAKE RIDGE",
      "LAKE SHORE",
      "LAKE VISTA",
      "LAMP LIGHT",
      "LAND GRANT",
      "LANDRUM CREEK",
      "LATIMER MILL",
      "LATIMER RIDGE",
      "LAUGHING TREE",
      "LAUREL GROVE",
      "LAUREL HAVEN",
      "LAUREL TRACE",
      "LAUREN KAY",
      "LAUREN LEIGH",
      "LAUREN WOOD",
      "LEBANON CHURCH",
      "LEDGE RUN",
      "LEE VAUGHN",
      "LEIGH CREEK",
      "LELAND GARRISON",
      "LEMON CREEK",
      "LENHARDT GROVE",
      "LEO LEWIS",
      "LESLIE OAK",
      "LEXINGTON PLACE",
      "LIBERTY CHURCH",
      "LIBERTY HILL",
      "LILY POND",
      "LIMA BAPTIST CHURCH",
      "LINCOLN CHAPEL",
      "LINDSEY BRIDGE",
      "LINDSEY HILL",
      "LINDSEY LAKE",
      "LINDSEY RIDGE",
      "LIONS CLUB",
      "LIONS PARK",
      "LISMORE PARK",
      "LITTLE BOTTOM",
      "LITTLE CREEK",
      "LITTLE MIKE",
      "LITTLE RIO",
      "LITTLE TEXAS",
      "LOCKHEED MARTIN",
      "LOCUST HILL",
      "LOFTY RIDGE",
      "LOG SHOALS",
      "LONE TREE",
      "LONESOME DOVE",
      "LONG SHADOW",
      "LONG SHOALS",
      "LOOK OFF",
      "LOOK UP LODGE",
      "LORD BYRON",
      "LOST LAKE",
      "LOST SWAMP",
      "LOST TRAIL",
      "LUCILLE SMITH",
      "MADDOX BRIDGE",
      "MADISON HAVEN",
      "MAGNOLIA MEADOW",
      "MAGNOLIA PLACE",
      "MALL CONNECTOR",
      "MANLEY CRAIN",
      "MAPLE CREEK",
      "MAPLE CREST",
      "MAPLE LAKE",
      "MAPLE LEAF",
      "MAPLE PARK",
      "MAPLE TREE",
      "MAPLESTEAD FARMS",
      "MARCIE RUSH",
      "MARKED BEECH",
      "MARY CAMILLA JUDSON",
      "MARY PEACE STERLING",
      "MASON FARM",
      "MATTHEWS CREEK",
      "MATTIE CAMPBELL",
      "MAULDIN FARMS",
      "MAXWELL FARM",
      "MAYFIELD CROSSING",
      "MAYS BRIDGE",
      "MCCULLOUGH SCHOOL",
      "MCKITTRICK BRIDGE",
      "MCMAHAN MILL",
      "MEADOW BROOK",
      "MEADOW CREEK",
      "MEADOW FIELD",
      "MEADOW FORK",
      "MEADOW TREE",
      "MEADOW WOOD",
      "MILFORD CHURCH",
      "MILFORD MALL",
      "MILL CREEK",
      "MILL PARK",
      "MILL VALLEY",
      "MISTY CREST",
      "MISTY GATE",
      "MISTY MOUNTAIN",
      "MITER SAW",
      "MONROE BRIDGE",
      "MOODY BRIDGE",
      "MOON ACRES",
      "MORGAN WOODS",
      "MOSSY BROOK",
      "MOSSY LEDGE",
      "MOTOR BOAT CLUB",
      "MOUNT LEBANON CHURCH",
      "MOUNT PILGRIM CHURCH",
      "MOUNT PILGRIM",
      "MOUNT VERNON",
      "MOUNT ZION",
      "MOUNTAIN CREEK CEMETERY",
      "MOUNTAIN CREEK CHURCH",
      "MOUNTAIN CREEK",
      "MOUNTAIN CREST",
      "MOUNTAIN FORK",
      "MOUNTAIN HEIGHT",
      "MOUNTAIN LAKE",
      "MOUNTAIN SLOPE",
      "MOUNTAIN VIEW SCHOOL",
      "MOUNTAIN VIEW",
      "MT LEBANON CHURCH",
      "MUSH CREEK HILL",
      "MUSH CREEK",
      "NASH MILL",
      "NASH VIEW",
      "NATURES PATH",
      "NEELY FARM",
      "NEELY FERRY",
      "NEELY MILL",
      "NIGH OAK",
      "NOBSKA LIGHT",
      "NOTRE DAME",
      "NUGGET RIDGE",
      "OAK ARBOR",
      "OAK CREST",
      "OAK EDGE",
      "OAK FOREST",
      "OAK GROVE",
      "OAK HAVEN",
      "OAK HILL",
      "OAK PARK",
      "OAK RIDGE",
      "OAK SPRINGS",
      "OAK WIND",
      "OIL CAMP CREEK",
      "OIL MILL",
      "OLDE ORCHARD",
      "OLIVER SCOTTS MILL",
      "ON THE LINE",
      "ONE OAK",
      "ONEAL CHURCH",
      "ORCHARD CREST",
      "ORCHARD FARMS",
      "PACE BRIDGE",
      "PACKS MOUNTAIN RIDGE",
      "PACKS MOUNTAIN",
      "PADDLE POND",
      "PALE MOON",
      "PALM SPRINGS",
      "PALMETTO VALLEY",
      "PANTHER PARK",
      "PAPER MILL",
      "PARIS CREEK",
      "PARIS GLEN",
      "PARIS MOUNTAIN",
      "PARIS VIEW",
      "PARK GREEN",
      "PARK PLACE",
      "PARK VIEW",
      "PARK VISTA",
      "PARK WOODRUFF",
      "PARKER CONE",
      "PARKER SLATTON",
      "PARKVIEW GREER",
      "PARNELL BRIDGE",
      "PATRIOTS PRIDE",
      "PATROL CLUB",
      "PEACE HAVEN",
      "PEACH ORCHARD",
      "PEACH RIDGE",
      "PEACH VALLEY",
      "PEARLE BROOK",
      "PEARSON LAKE",
      "PEBBLE CREEK",
      "PEBBLE SPRINGS",
      "PEBBLE STONE",
      "PECAN GROVE",
      "PELHAM COMMONS",
      "PELHAM FALLS",
      "PELHAM PARK",
      "PELHAM SQUARE",
      "PERSIMMON RIDGE",
      "PETE HOLLIS",
      "PETER MCCORD",
      "PETERS FORK",
      "PHEASANT RIDGE",
      "PHILLIPS MCCALL",
      "PICKET POST",
      "PIEDMONT GOLF COURSE",
      "PIEDMONT PARK",
      "PILGRIMS POINT",
      "PINE CREEK",
      "PINE CREST",
      "PINE FOREST",
      "PINE FORGE",
      "PINE GROVE",
      "PINE KNOLL",
      "PINE LAKE",
      "PINE LOG FORD",
      "PINE MEADOW",
      "PINE NEEDLE",
      "PINE RIDGE",
      "PINE THICKET",
      "PINE VALLEY",
      "PINE VIEW",
      "PINEY MOUNTAIN",
      "PINK CAMPBELL",
      "PINK DILL MILL",
      "PINNACLE LAKE",
      "PIPE LINE",
      "PLACID FOREST",
      "PLANTERS ROW",
      "PLAYER ESTATES",
      "PLEASANT BROOK",
      "PLEASANT GROVE",
      "PLEASANT HILL",
      "PLEASANT RETREAT",
      "PLUMLEY SUMMIT",
      "POINSETT COMMON",
      "POINT OF VIEW",
      "POLLARD DALE",
      "PONCE DELEON",
      "POND BLUFF",
      "PONDERS RAY",
      "POPLAR HILL",
      "POPLAR RIDGE",
      "POPLAR VALLEY",
      "POWERS GARDEN",
      "PREWETTE HILL",
      "PRINCE WILLIAMS",
      "PROSPECT BRIDGE",
      "QUAIL HOLLOW",
      "QUAIL MEADOW",
      "QUAIL RUN",
      "QUIET CREEK",
      "QUIET LAKE",
      "RABON CHASE",
      "RAES CREEK",
      "RAPID RIVER",
      "RAWLINGS HIDE",
      "RAY ROBERTS",
      "RED CARDINAL",
      "RED CHERRY",
      "RED FOX",
      "RED HILL",
      "RED HOLLY",
      "RED JONATHAN",
      "RED OAK",
      "RED ROBIN",
      "RED RUN",
      "RED TURNER",
      "REEDY ACRES",
      "REEDY FORK",
      "REEDY POINTE",
      "REEDY SPRINGS",
      "REGENCY HILL",
      "REGENTS GATE",
      "REID SCHOOL",
      "RENAISSANCE ROW",
      "REQUEST JOHNS",
      "REVIS CREEK",
      "RIDGE CROSSING",
      "RIDGE PASS",
      "RIDGE ROCK",
      "RIDGE SPRINGS",
      "RILEY SMITH",
      "RIMMON HILL",
      "RIO VISTA",
      "RISING SUN",
      "RIVER BEND",
      "RIVER BIRCH",
      "RIVER FALLS LODGE",
      "RIVER FALLS",
      "RIVER FOREST",
      "RIVER HOME",
      "RIVER MEADOWS",
      "RIVER OAKS",
      "RIVER PARK",
      "RIVER ROCK",
      "RIVER SIDE",
      "RIVER SUMMIT",
      "RIVER WAY",
      "RIVERSIDE CHASE",
      "RIVERSIDE TOWNE",
      "ROBERTS HILL",
      "ROBIE ANN",
      "ROBIN HOOD",
      "ROCK QUARRY",
      "ROCK SIDE",
      "ROCKY CREEK",
      "ROCKY FORD",
      "ROCKY KNOLL",
      "ROCKY SLOPE",
      "ROCKY TOP",
      "ROE CENTER",
      "ROE FORD",
      "ROLLING CREEK",
      "ROPER MOUNTAIN",
      "ROSE PINK",
      "ROWAN VALLEY",
      "ROY REYNOLDS",
      "ROYAL HILL",
      "RUBY DONALD",
      "RUDDY CREEK",
      "RUSTY BROOK",
      "RUTLEDGE LAKE",
      "RYANS RUN",
      "RYDER CUP",
      "SADDLE CREEK",
      "SAGE GLEN",
      "SALLY GILREATH",
      "SALUDA FERN",
      "SALUDA HILL CHURCH",
      "SALUDA LAKE",
      "SAM LANGLEY",
      "SAN BRUNO",
      "SANDY FLAT",
      "SANDY RIDGE",
      "SANIBEL OAKS",
      "SATCHEL FORD",
      "SAW MILL",
      "SCOTCH ROSE",
      "SCOTTS BLUFF",
      "SEATTLE SLEW",
      "SECOND END",
      "SEVEN OAKS",
      "SEYLE ST",
      "SHADY OAK",
      "SHANNON CREEK",
      "SHANNON LAKE",
      "SHILOH BEND",
      "SHORT BRANCH",
      "SILVER CREEK",
      "SILVER RIDGE",
      "SILVER SHOALS",
      "SILVER VIEW",
      "SIMPLY LESS",
      "SINGLE OAK",
      "SKY RANCHE",
      "SLATTON SHOALS",
      "SLEEPY RIVER",
      "SLIDING ROCK",
      "SMITH TRACTOR",
      "SMYTHE MILL",
      "SNAP CREEK",
      "SOURWOOD BROOK",
      "SOUTH END",
      "SOUTH FORTY",
      "SOUTHERN PINE",
      "SPARROW HAWK",
      "SPAULDING FARM",
      "SPENCER CREEK",
      "SPRING CROSSING",
      "SPRING FELLOW",
      "SPRING FOREST",
      "SPRING GARDEN",
      "SPRING PARK",
      "SPRUCE CREEK",
      "SQUIRES CREEK",
      "ST ANDREWS",
      "ST AUGUSTINE",
      "ST CHARLES",
      "ST FRANCIS",
      "ST LAURENT",
      "ST LUKE METHODIST CHURCH",
      "ST MARK",
      "ST MATTHEWS",
      "ST STEPHEN",
      "STACY KAY",
      "STAMEY VALLEY",
      "STANDING SPRINGS",
      "STAPLEFORD PARK",
      "STATE PARK",
      "STAUNTON BRIDGE",
      "STEEL CITY",
      "STEPHEN GARRETT",
      "STERLING GROVE",
      "STEWART HILL",
      "STEWART LAKE",
      "STILL CREEK",
      "STONE DALE",
      "STONE MEADOW",
      "STONE RIDGE",
      "STONE SHIELD",
      "STONEY POINT",
      "STRATTON CHAPEL",
      "STREAM RUN",
      "SUE CLEVELAND SCHOOL",
      "SUGAR OAK",
      "SULLIVAN GROVE",
      "SULPHUR SPRINGS",
      "SUMMER GLEN",
      "SUMMER ROSE",
      "SUMMER VALLEY",
      "SUNNY VALLEY",
      "SUNSET GLORY",
      "SUNSET MAPLE",
      "SUNSET MOUNTAIN",
      "SUTHERLAND HILL",
      "SWAMP RABBIT",
      "SWAN VIEW",
      "SWEET GUM VALLEY",
      "SWEET JULIET",
      "SWEET WATER",
      "SWEET WILLIAM",
      "SYLVIA SPRING",
      "T E BROWN",
      "TABLE ROCK STATE PARK",
      "TABLE ROCK",
      "TALL BIRCH",
      "TALL PINES",
      "TALL POPLAR",
      "TALL TREE",
      "TALLEY BRIDGE",
      "TANNER PRICE",
      "TAYLOR RIDGE",
      "TEA OLIVE",
      "TERRA TRACE",
      "TERRAPIN CROSS",
      "TERRY CREEK",
      "TERRY SHOP",
      "TEX MCCLURE",
      "THE CLIFFS",
      "THOMAS EDWARDS",
      "THORN RIDGE",
      "THREE OAK",
      "THREE SPRINGS",
      "TIGER BRIDGE",
      "TIGERVILLE ELEMENTARY SCHOOL",
      "TIMBER GLEN",
      "TIMBER ROCK",
      "TINY TIME",
      "TOUCH ME NOT",
      "TRAMMELL MOUNTAIN",
      "TRAVEL AIR",
      "TREATY POINT",
      "TRIDENT MAPLE",
      "TRILLIUM CREEK",
      "TRIPLE CREEK",
      "TROTTERS FIELD",
      "TUBBS MOUNTAIN",
      "TURKEY CREEK",
      "TURKEY STRUT",
      "TURNER BARTON",
      "TURNING LEAF",
      "TURTLE CREEK",
      "TWIN SPRINGS",
      "TYGER BRIDGE",
      "TYGER MEADOW",
      "VALLEY CREEK",
      "VALLEY DALE",
      "VALLEY OAK",
      "VALLEY VIEW",
      "VAN PATTON",
      "VERNER SPRINGS",
      "VIA DELROSA",
      "VICTOR HILL",
      "VIEW POINT",
      "VIEW SUMMIT",
      "VILLAGE MILL",
      "VILLAGE SQUARE",
      "VILLAGE VISTA",
      "VON HOLLEN",
      "WADE HAMPTON",
      "WAKE FOREST",
      "WAKE HILL",
      "WALKER SPRINGS",
      "WALLA WALLA",
      "WALLACE ST",
      "WALNUT CREST",
      "WALNUT TRACE",
      "WALNUT VALLEY",
      "WAR ADMIRAL",
      "WASHINGTON CHURCH",
      "WATERS EDGE",
      "WATERS REACH",
      "WATERS RUN",
      "WATKINS BRIDGE",
      "WATSON MOUNTAIN",
      "WAVERLY HALL",
      "WAYCROSS CHURCH",
      "WEBB CREEK",
      "WHISPERING PINES",
      "WHITE EMPRESS",
      "WHITE HAWK",
      "WHITE HORSE",
      "WHITE OAK",
      "WICKS CREEK",
      "WILD DOGWOOD",
      "WILD GEESE",
      "WILD GINGER",
      "WILD MINT",
      "WILD ORCHARD",
      "WILD TURKEY",
      "WILKES LEE",
      "WILL CENTER",
      "WILLIAM MCALISTER",
      "WILLIAM SETH",
      "WILLOW CREEK",
      "WILLOW FALLS",
      "WILLOW GROVE",
      "WILSON BRIDGE",
      "WINDING BROOK",
      "WINDING HOLLOW",
      "WINDING OAKS",
      "WINDING ROCK",
      "WINDSOR CREEK",
      "WINDSWEPT KNOLL",
      "WINDWARD PEAK",
      "WINDY BLUFF",
      "WINDY OAK",
      "WINSTONS CHASE",
      "WONDERLAND RANGE",
      "WOOD CREEK",
      "WOOD HAYES",
      "WOOD HEIGHTS",
      "WOOD HOLLOW",
      "WOOD RIVER",
      "WOODLAND CHASE",
      "WOODLAND HILLS",
      "WOODMONT SCHOOL",
      "WOODRUFF INDUSTRIAL",
      "WOODRUFF OAKS",
      "WOODRUFF PARK",
      "WOODS CHAPEL",
      "WOODS CROSSING",
      "WOODS EDGE",
      "WOODS LAKE",
      "WOODY CREEK",
      "YACHT CLUB",
      "YOUNG HARRIS",
      "YOUTH CAMP"
  };

  private static final CodeSet CALL_LIST = new CodeSet(
      "2ND ALARM - FULLY INVOLVED STRUCTURE FIRESTRUCT FIRE RESI SINGLE FAMILY",
      "ABDOMINAL PAIN",
      "ABNORMAL BEHAVIOR",
      "AIRCRAFT EMERGENCY UNKNOWN",
      "ALARM CARBON MONOXIDE",
      "ALARM COMMERCIAL",
      "ALARM HIGH LIFE HAZARD",
      "ALARM HIGH RISE",
      "ALARM MULTI OCCUPANCY",
      "ALARM RESIDENTIAL",
      "ALLERGIC REACTION",
      "ALLERGIES/ENVENOMATIONS",
      "ALLERGIES/ENVEN",
      "ANIMAL BITE",
      "ANIMAL BITE/ATTACK",
      "ASSAULT",
      "ASSAULT/SEXUAL ASSAU",
      "ASSAULT/SEXUAL ASSAULT",
      "AUTO AID/STRUCTURE FIRE",
      "AUTO/PEDESTRIAN_D2-M",
      "AUTOMATIC CRASH NOTI",
      "AUTOMATIC CRASH NOTIFICATION",
      "BACK PAIN",
      "BACK PAIN_A1",
      "BACK PAIN (NON TRAUMATIC)",
      "BREATHING PROBLEMS",
      "BURNS OR EXPLOSION",
      "ALARM CARBON MONOXID",
      "CARD UPDATED - FUEL SPILLFUEL SPILL",
      "CARDIAC ARREST",
      "CARDIAC/RESP ARREST",
      "CARDIAC/RESP. ARRES",
      "CARDIAC/RESP. ARREST",
      "CHEST PAIN",
      "CHEST PAIN / CHEST D",
      "CHEST PAIN / CHEST DISCOMFOR",
      "CHEST PAIN/DISCOMFOR",
      "CHOKING",
      "CITIZEN ASSIST",
      "CITIZEN ASSIST/SERVI",
      "CITIZEN ASSIST/SERVI",
      "CITIZEN ASSIST/SERVICE CALL",
      "CO INHALATION HAZMAT",
      "CO/INHALATION/HAZMAT",
      "CONFINED SPACE/STRUCT COLLAPSE(A)",
      "CONVULSIONS/SEIZURES",
      "DIABETIC PROBLEMS",
      "DROWNING OR DIVING INCIDENT",
      "DROWNING/DIVING ACCI",
      "DUMPSTER RUBBISH FIRE",
      "ELECTRICAL HAZARD",
      "ELECTROCUTION/LIGHTN",
      "ELEVATOR RESCUE",
      "ELEVATOR/ESCALATOR RESCUE",
      "EMS STANDBY",
      "EMS STANDBY REQUEST",
      "EMS STANDBY REQUESTE",
      "EXPLOSION",
      "EYE PROBLEM/INJURY",
      "FALLS",
      "FUEL SPILL",
      "FUEL SPILL/FUEL ODOR",
      "GAS LEAK",
      "GAS LEAK/GAS ODOR",
      "HAZMAT",
      "HEADACHE",
      "HEART PROBLEMS",
      "HEAT OR COLD EXPOSURE",
      "HEAT/COLD EXPOSURE",
      "HEMORRHAGE LACERATION",
      "HEMORRHAGE/LACERATIO",
      "HEMORRHAGE/LACERATION",
      "HIGH ANGLE RESCUE",
      "INACCESSIBLE ENTRAPMENT",
      "INACCESSIBLE/ENTRAPMENT",
      "LIGHTNING STRIKE",
      "LOST PERSON",
      "MEDICAL ALARM",
      "MOTOR VEHICLE COLL W/ ENTRAP",
      "MOTOR VEHICLE COLLIS",
      "MOTOR VEHICLE COLLISION",
      "MOTOR VEHICLE COLLISION INJURY",
      "MOTOR VEHICLE COLLISION ENTRAP",
      "MOTOR VEHICLE COLLISION/INJURY",
      "MUTUAL AID",
      "MUTUAL AID/ASSIST OUTSIDE AGEN",
      "ODOR",
      "ODOR (STRANGE/UNKNOWN)",
      "OFFICER_FOLLOW UP",
      "OUTSIDE FIRE",
      "OUTSIDE FIRE DUMPSTER/RUBISH",
      "OUTSIDE FIRE WADE",
      "OUTSIDE FIRE WILDLAND",
      "OUTSIDE TANK FIRE",
      "OVERDOSE",
      "OVERDOSE/POISONING",
      "PREGNANCY OB",
      "PREGNANCY/CHILDBIRTH",
      "PSYCHIATRIC/ABNORMAL",
      "PSYCHIATRIC/ABNORMAL BEHAVIOR",
      "SEIZURES",
      "SERVICE CALL",
      "SICK PERSON",
      "SMOKE INVESTIGATION",
      "SMOKE INVESTIGATION OUTSIDE",
      "SPECIAL ASSIGNMENT",
      "STAB/GSW/PENETRATIN",
      "STAB/GSW/PENETRATING",
      "STAB/GSW/PENETRATING INJURY",
      "STABBING OR GSW",
      "STANDBY: LAW",
      "STANDBY: STRUCTURE F",
      "STANDBY: SWAT",
      "STROKE",
      "STROKE/TIA",
      "STRUCT FIRE HIGH LIFE HAZARD",
      "STRUCT FIRE RESI MUL",
      "STRUCT FIRE RESI MULTI FAMILY",
      "STRUCT FIRE RESI SINGLE FAMILY",
      "STRUCTURE FIRE COMMERCIAL",
      "TRAFFIC INCIDENT",
      "TRAFFIC_TRAFFIC STOP",
      "TRAFFIC/TRANSPORT",
      "TRAFFIC/TRANSPORT IN",
      "TRAFFIC/TRANSPORT INCIDENT",
      "TRAIN & RAIL FIRE",
      "TRAUMATIC INJURY",
      "UNCONSCIOUS",
      "UNCONSCIOUS/FAINTING",
      "UNKNOWN PROBLEM",
      "VEHICLE FIRE",
      "VEHICLE FIRE COMM/BOX/MOT HOME",
      "VEHICLE FIRE COMMERCIAL",
      "WATER RESCUE",
      "WATER RESCUE/SINKING VEHICLE",
      "WATERCRAFT EMERG/COLLISION",
      "WILDLAND FIRE",
      "WORKING VEH FIRE THREATENING CAMPERVEHICLE FIRE",
      "ZGF STRUCT FIRE REDUCED RESPON",
      "ZTP_ACCIDENT_HIT AND RUN",
      "ZTP_ACCIDENT_INJURIES",
      "ZTP_ACCIDENT_NO INJURIES",
      "ZTP_ACCIDENT_PRIVATE PROPERTY",
      "ZTP_ALARM_AUDIBLE",
      "ZTP_ALARM_COMMERCIAL SILENT",
      "ZTP_ALARM_RESIDENTIAL PANIC",
      "ZTP_ANIMAL_ANIMAL BITE",
      "ZTP_ANIMAL_LOOSE",
      "ZTP_ASSAULT",
      "ZTP_BREAKING AND ENTERING BURG",
      "ZTP_BURGLARY_AUTO/VEHICLES",
      "ZTP_BUSINESS CHECK",
      "ZTP_CHECK_WELFARE CHECK",
      "ZTP_CODES ENFORCEMENT",
      "ZTP_DAMAGE_MALICIOUS",
      "ZTP_DISTURBANCE",
      "ZTP_DOMESTIC_VERBAL",
      "ZTP_EMS REQ ASSISTANCE",
      "ZTP_ESCORT_ADULT",
      "ZTP_FIRE_CALL",
      "ZTP_FRAUD_FORGERY/DECEIT",
      "ZTP_HELP_ROUTINE ASSIST",
      "ZTP_LARCENY_PETIT LARCENY",
      "ZTP_MINOR IN POSS TOBACCO",
      "ZTP_NOISE_LOUD MUSIC",
      "ZTP_NON CRIMINAL SERVICE",
      "ZTP_OFFICER SIDE JOB",
      "ZTP_OFFICER_EXTRA PTRL BUS/RES",
      "ZTP_OFFICER_FOLLOW UP",
      "ZTP_OFFICER_REPORT TO",
      "ZTP_REPO/PP TOW",
      "ZTP_ROADWAY_OBSTRUCTION",
      "ZTP_SEE COMPLAINANT",
      "ZTP_SEXUAL_OTHER",
      "ZTP_SHOPLIFTING",
      "ZTP_SUSPICIOUS_PERSON",
      "ZTP_THREATENING CALLS",
      "ZTP_TRAFFIC_DUI",
      "ZTP_TRAFFIC_RECKLESS DRIVER",
      "ZTP_TRAFFIC_TRAFFIC STOP",
      "ZTP_TRAFFIC_WORKING RADAR AT LN",
      "ZTP_TRAFFIC_WORKING RADAR AT LS",
      "ZTP_TRESPASSING",
      "ZTP_VEHICLE_STRANDED MOTORIST",
      "ZTP_VEHICLE_SUSPICIOUS",
      "ZTP_VICE_NARCOTICS"
 );
}
