package net.anei.cadpage.parsers.VT;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.FieldProgramParser;
import net.anei.cadpage.parsers.MsgInfo.Data;
import net.anei.cadpage.parsers.MsgInfo.MsgType;

public class VTLamoilleCountyParser extends FieldProgramParser {
  private String timeString;
  private boolean unitInfo;
  private Map<String, String> unitName;

  public VTLamoilleCountyParser() {
    this("LAMOILLE COUNTY", "VT");
  }

  VTLamoilleCountyParser(String defCity, String defState) {
    super(CITY_LIST, defCity, defState,
          "ACTIVE_ALERT_NOTIFICATION%EMPTY! Incident_Number:ID! Responsible_Agency:SRC! Call_Type:CALL! Incident_Location:ADDRCITYST/S " +
              "Incident_Start_Time:SKIP! Incident_Narrative:INFO! INFO/N+");
    setupGpsLookupTable(GPS_LOOKUP_TABLE);
    setupCities(MISSPELLED_CITIES);
  }

  @Override
  public String getAliasCode() {
    return "VTLamoilleCounty";
  }

  @Override
  public String getFilter() {
    return "lcsd.dispatch.alerts@gmail.com";
  }

  @Override
  public boolean parseMsg(String subject, String body, Data data) {
    if (!subject.startsWith("Active Alert - ")) return false;
    if (!parseFields(body.split("\n"), data)) return false;
    data.strAddress = data.strAddress.replace("Glen Dr", "Glenn Dr");
    return true;
  }

  @Override
  public Field getField(String name) {
    if (name.equals("ADDRCITYST")) return new MyAddressCityStateField();
//    if (name.equals("INFO")) return new MyInfoField();
    return super.getField(name);
  }

  private static final Pattern TRAIL_UNIT_PTN = Pattern .compile("(.*?)[, ]+(?:APT|LOT|RM|ROOM|UNIT) *(\\S+)", Pattern.CASE_INSENSITIVE);
  private static final Pattern TRAIL_ST_ZIP_PTN = Pattern.compile("(.*?)[, ]+(NH|NY|PQ|QC|VT)(?:[, ]+(\\d+))?", Pattern.CASE_INSENSITIVE);
  private static final Pattern APT_CITY_PTN = Pattern.compile("#(\\S+?)\\.? +(.*)");

  private class MyAddressCityStateField extends AddressCityField {
    @Override
    public void parse(String field, Data data) {

      String apt = "";
      Matcher match = TRAIL_UNIT_PTN.matcher(field);
      if (match.matches()) {
        field = match.group(1);
        apt = match.group(2);
      }

      // There may or may not be a comma separating the state/zip field
      // so we will check it for ourselves
      String zip = null;
      match = TRAIL_ST_ZIP_PTN.matcher(field);
      if (match.matches()) {
        field = match.group(1).trim();
        data.strState = match.group(2).toUpperCase();
        zip = match.group(3);
      }
      super.parse(field, data);

      int pt = data.strAddress.lastIndexOf(',');
      if (pt >= 0) {
        data.strApt = append(data.strApt, "-", data.strAddress.substring(pt+1).trim());
        data.strAddress = data.strAddress.substring(0,pt).trim();
      }

      match = APT_CITY_PTN.matcher(data.strCity);
      if (match.matches()) {
        data.strApt = append(data.strApt, "-", match.group(1));
        data.strCity = match.group(2);
      }

      String fixCity = MISSPELLED_CITIES.getProperty(data.strCity.toUpperCase());
      if (fixCity != null) data.strCity = fixCity;

      if (zip != null && data.strCity.isEmpty()) data.strCity = zip;

      data.strApt = append(data.strApt, "-", apt);
    }

    @Override
    public String getFieldNames() {
      return super.getFieldNames() + " ST";
    }
  }

  private static final Pattern ZIP_APT_PTN = Pattern.compile("(\\d{5}|J0[A-Z0-9 ]{3,5})(?: *# *(.*))?");
  private static final Pattern STATE_ZIP_APT_PTN = Pattern.compile("(VT|VRT|VVT|NH|NY|PQ|QC|Vermont)(?: *\\d{5}|J0[A-Z0-9 ]{3,5}())?(?: *# *(.*))?", Pattern.CASE_INSENSITIVE);
  private static final Pattern CITY_ST_ZIP_PTN = Pattern.compile("(.*?)(?: (VT|NH|NY|PQ|QC))?(?: +(\\d{5}|J0[A-Z0-9 ]{3,5}))?", Pattern.CASE_INSENSITIVE);
  private class MyAddressCityField extends AddressCityField {
    @Override
    public void parse(String field, Data data) {
      String addr = "";
      String apt = "";
      while (true) {
        Parser p = new Parser(field);
        String part = p.getLastOptional(',');

        Matcher match = ZIP_APT_PTN.matcher(part);
        if (match.matches()) {
          data.strCity = match.group(1);
          apt = getOptGroup(match.group(2));
          part = p.getLastOptional(',');
        }

        match = STATE_ZIP_APT_PTN.matcher(part);
        if (match.matches()) {
          part = match.group(1).toUpperCase();
          if (part.startsWith("V")) part = "VT";
          data.strState = part;
          data.strCity = getOptGroup(match.group(2));
          apt = append(getOptGroup(match.group(3)), "-", apt);;
          part = p.getLastOptional(',');
        }

        if (!part.isEmpty()) {
          match = CITY_ST_ZIP_PTN.matcher(part);
          if (match.matches()) {
            part = match.group(1).trim();
            String state = match.group(2);
            if (state != null) data.strState = state.toUpperCase();
          }
        }
        part = part.replace(".", "");
        if (part.equalsIgnoreCase("StAlbans")) part = "St Albans";
        data.strCity = part;

        String tmp = p.getLast(',');
        if (tmp.startsWith("#")) {
          apt = append(tmp.substring(1).trim(), "-", apt);
          addr = p.getLast(',');
        } else {
          addr = tmp;
        }

        // If we end up with a state code for the address, something got sorted out of order
        // Drop the last token, reset everything and try again :(
        match = STATE_ZIP_APT_PTN.matcher(addr);
        if (match.matches()) {
          addr = apt = data.strState = data.strCity = "";
          int pt = field.lastIndexOf(',');
          if (pt < 0) abort();
          field = field.substring(0,pt).trim();
          continue;
        }

        // Otherwise the hard part is done
        data.strPlace = p.get();
        break;
      }

      if (!data.strCity.isEmpty()) {
        parseAddress(addr, data);
      } else {
        parseAddress(StartType.START_ADDR, FLAG_ANCHOR_END, addr, data);
      }

      data.strApt = append(data.strApt, "-", apt);
    }

    @Override
    public String getFieldNames() {
      return "PLACE ADDR CITY ST APT";
    }
  }

  private static final Pattern INFO_GPS_PTN = Pattern.compile("(.*) ([-+]?\\d{3}\\.\\d{5,}, *[-+]?\\d{3}\\.\\d{5,})");
  private static final Pattern UNIT_INFO_PATTERN_1 = Pattern.compile("Unit Id +(\\d):(.*)"),
                               UNIT_INFO_PATTERN_2 = Pattern.compile("(Dispatched|Enroute|On Scene|Cleared) +(\\d): +(\\d\\d/\\d\\d/\\d{4}) +(\\d\\d:\\d\\d)"),
                               UNIT_INFO_PATTERN_3 = Pattern.compile("(?:Medical|Fire) \\d:.*");
  private class MyInfoField extends InfoField {
    @Override
    public void parse(String field, Data data) {
      String uName = "";
      if (field.equals("")) return;
      if (field.startsWith("-----") && field.endsWith("-----")) return;

      if (data.strGPSLoc.isEmpty()) {
        Matcher match = INFO_GPS_PTN.matcher(field);
        if (match.matches()) {
          field = match.group(1).trim();
          setGPSLoc(match.group(2), data);
        }
      }

      if (field.equals("Units")) {
        unitInfo = true;
        return;
      }
      if (unitInfo) {
        Matcher m = UNIT_INFO_PATTERN_3.matcher(field);
        if (m.matches()) return;
        m = UNIT_INFO_PATTERN_1.matcher(field);
        if (m.matches()) {
          uName = m.group(2).trim();
          unitName.put(m.group(1), uName);
          data.strUnit = append(data.strUnit, ",", uName);
          return;
        }
        m = UNIT_INFO_PATTERN_2.matcher(field);
        if (m.matches()) {
          String entry = m.group(1);
          if (data.strTime.length() == 0 && entry.equals("Dispatched")) {
            data.strDate = m.group(3);
            data.strTime = m.group(4);
          }
          if (entry.equals("On Scene")) data.msgType = MsgType.RUN_REPORT;
          uName = getOptGroup(unitName.get(m.group(2)));
          if (uName == null) uName = "Unit "+m.group(2);
          field = uName+" "+entry+" "+m.group(3)+" "+m.group(4);
          timeString = append(timeString, "\n", field);
        }
        return;
      }
      data.strSupp = append(data.strSupp, "\n", field);
    }

    @Override
    public String getFieldNames() {
      return super.getFieldNames()+" GPS UNIT DATE TIME";
    }
  }

  @Override
  protected String adjustGpsLookupAddress(String address) {
    return address.toUpperCase();
  }

  private static final Properties GPS_LOOKUP_TABLE = buildCodeTable(new String[] {
      "54 W MAIN CIR",                        "+44.508832,-72.969448"
  });

  private static final String[] CITY_LIST = new String[]{

      // Addison County ************************************
      // City
      "VERGENNES",

      // Towns
      "ADDISON",
      "BRIDPORT",
      "BRISTOL",
      "CORNWALL",
      "FERRISBURGH",
      "GOSHEN",
      "GRANVILLE",
      "HANCOCK",
      "LEICESTER",
      "LINCOLN",
      "MIDDLEBURY",
      "MONKTON",
      "NEW HAVEN",
      "ORWELL",
      "PANTON",
      "RIPTON",
      "SALISBURY",
      "SHOREHAM",
      "STARKSBORO",
      "VERGENNES",
      "WALTHAM",
      "WEYBRIDGE",
      "WHITING",

      // Census-designated places
      "BRISTOL",
      "EAST MIDDLEBURY",
      "LINCOLN",
      "MIDDLEBURY",
      "NEW HAVEN",
      "SOUTH LINCOLN",

      // Other unincorporated communities
      "BREAD LOAF",
      "CHIMNEY POINT",
      "SATANS KINGDOM",

      // Bennington County *********************************
      // Towns
      "ARLINGTON",
      "BENNINGTON",
      "DORSET",
      "GLASTENBURY",
      "LANDGROVE",
      "MANCHESTER",
      "PERU",
      "POWNAL",
      "READSBORO",
      "RUPERT",
      "SANDGATE",
      "SEARSBURG",
      "SHAFTSBURY",
      "STAMFORD",
      "SUNDERLAND",
      "WINHALL",
      "WOODFORD",

      // Villages
      "MANCHESTER VILLAGE",
      "NORTH BENNINGTON",
      "OLD BENNINGTON",

      // Census-designated places
      "ARLINGTON",
      "BENNINGTON",
      "DORSET",
      "MANCHESTER CENTER",
      "MANCHESTER CTR",
      "READSBORO",
      "SOUTH SHAFTSBURY",


      // Caledonia County **************************************
      // Towns
      "BARNET",
      "BURKE",
      "DANVILLE",
      "GROTON",
      "HARDWICK",
      "KIRBY",
      "LYNDON",
      "NEWARK",
      "PEACHAM",
      "RYEGATE",
      "SHEFFIELD",
      "ST JOHNSBURY",
      "STANNARD",
      "SUTTON",
      "WALDEN",
      "WATERFORD",
      "WHEELOCK",

      // Villages

      "BURKE HOLLOW",
      "EAST HARDWICK",
      "EAST LYNDON",
      "EAST RYEGATE",
      "EAST ST JOHNSBURY",
      "LOWER WATERFORD",
      "LYNDON CORNER",
      "LYNDONVILLE",
      "MACKVILLE",
      "MCINDOE FALLS",
      "PASSUMPSIC",
      "RYEGATE CORNER",
      "SOUTH KIRBY",
      "SOUTH RYEGATE",
      "ST JOHNSBURY CENTER",
      "UPPER WATERFORD",
      "WEST BURKE",

      // Census-designated places
      "BARNET",
      "DANVILLE",
      "EAST BURKE",
      "GROTON",
      "HARDWICK",
      "LYNDON",
      "LYNDON CENTER",
      "PEACHAM",
      "SHEFFIELD",
      "ST JOHNSBURY",
      "SUTTON",

      // Chittenden County *************************************
      // Cities
      "BURLINGTON",
      "SOUTH BURLINGTON",
      "WINOOSKI",

      // Towns
      "BOLTON",
      "CHARLOTTE",
      "COLCHESTER",
      "ESSEX",
      "HINESBURG",
      "HUNTINGTON",
      "JERICHO",
      "MILTON",
      "RICHMOND",
      "SHELBURNE",
      "ST GEORGE",
      "UNDERHILL",
      "WESTFORD",
      "WILLISTON",
      "VILLAGES",
      "ESSEX JUNCTION",
      "JERICHO",

      //Census-designated places
      "BOLTON",
      "BOLTON VALLEY",
      "EAST CHARLOTTE",
      "HANKSVILLE",
      "HINESBURG",
      "HUNTINGTON",
      "HUNTINGTON CENTER",
      "MILTON",
      "RICHMOND",
      "SHELBURNE",
      "UNDERHILL CENTER",
      "UNDERHILL FLATS",
      "WEST CHARLOTTE",
      "WESTFORD",

      // Unincorporated communities
      "BUELS GORE",
      "JONESVILLE",

      // Franklin County ***************************************
      // City
      "ST ALBANS",

      // Towns
      "BAKERSFIELD",
      "BERKSHIRE",
      "ENOSBURG",
      "FAIRFAX",
      "FAIRFIELD",
      "FLETCHER",
      "FRANKLIN",
      "GEORGIA",
      "HIGHGATE",
      "MONTGOMERY",
      "RICHFORD",
      "SHELDON",
      "SWANTON",

      // Villages
      "ENOSBURG FALLS",
      "SWANTON VILLAGE",

      // Census-designated places
      "FAIRFAX",
      "RICHFORD",

      // Lamoille County

      // Towns
      "BELVIDERE",
      "CAMBRIDGE",
      "EDEN",
      "ELMORE",
      "HYDE PARK",
      "JOHNSON",
      "MORRISTOWN",
      "ONOSBURG",
      "STOWE",
      "WATERVILLE",
      "WOLCOTT",

      // Villages
      "CAMBRIDGE",
      "HYDE PARK",
      "JEFFERSONVILLE",
      "JOHNSON",
      "MORRISVILLE",

      // Census-designated place
      "STOWE",

      // Unincorporated community
      "MOSCOW",

      // Grand Isle County ***************************************
      // Towns
      "ALBURGH",
      "GRAND ISLE",
      "ISLE LA MOTTE",
      "NORTH HERO",
      "SOUTH HERO",

      // Grafton County ******************************************
      // City
      "LEBANON",

      // Towns
      "ALEXANDRIA",
      "ASHLAND",
      "BATH",
      "BENTON",
      "BETHLEHEM",
      "BRIDGEWATER",
      "BRISTOL",
      "CAMPTON",
      "CANAAN",
      "DORCHESTER",
      "EASTON",
      "ELLSWORTH",
      "ENFIELD",
      "FRANCONIA",
      "GRAFTON",
      "GROTON",
      "HANOVER",
      "HAVERHILL",
      "HEBRON",
      "HOLDERNESS",
      "LANDAFF",
      "LINCOLN",
      "LISBON",
      "LITTLETON",
      "LYMAN",
      "LYME",
      "MONROE",
      "ORANGE",
      "ORFORD",
      "PIERMONT",
      "PLYMOUTH",
      "RUMNEY",
      "SUGAR HILL",
      "THORNTON",
      "WARREN",
      "WATERVILLE VALLEY",
      "WENTWORTH",
      "WOODSTOCK",

      // Township
      "LIVERMORE",

      // Census-designated places
      "ASHLAND",
      "BETHLEHEM",
      "BRISTOL",
      "CANAAN",
      "ENFIELD",
      "HANOVER",
      "LINCOLN",
      "LISBON",
      "LITTLETON",
      "MOUNTAIN LAKES",
      "NORTH HAVERHILL",
      "NORTH WOODSTOCK",
      "PLYMOUTH",
      "WOODSVILLE",

      // Villages
      "EAST HEBRON",
      "ENFIELD CENTER",
      "ETNA",
      "GLENCLIFF",
      "LYME CENTER",
      "MONTCALM",
      "PIKE",
      "STINSON LAKE",
      "WEST LEBANON",

      // Orange County *******************************************
      // Towns
      "BRADFORD",
      "BRAINTREE",
      "BROOKFIELD",
      "CHELSEA",
      "CORINTH",
      "FAIRLEE",
      "NEWBURY",
      "ORANGE",
      "RANDOLPH",
      "STRAFFORD",
      "THETFORD",
      "TOPSHAM",
      "TUNBRIDGE",
      "VERSHIRE",
      "WASHINGTON",
      "WEST FAIRLEE",
      "WILLIAMSTOWN",

      // Villages
      "NEWBURY",
      "WELLS RIVER",

      // Census-designated places
      "BRADFORD",
      "CHELSEA",
      "FAIRLEE",
      "RANDOLPH",
      "WILLIAMSTOWN",

      // Unincorporated community
      "POST MILLS",


      // Orleans County ********************************************
      // City
      "NEWPORT",

      // Towns
      "ALBANY",
      "BARTON",
      "BROWNINGTON",
      "CHARLESTON",
      "COVENTRY",
      "CRAFTSBURY",
      "DERBY",
      "GLOVER",
      "GREENSBORO",
      "HOLLAND",
      "IRASBURG",
      "JAY",
      "LOWELL",
      "MORGAN",
      "TROY",
      "WESTFIELD",
      "WESTMORE",

      // Villages
      "BEEBE PLAIN",
      "DERBY CENTER",
      "DERBY LINE",
      "NORTH TROY",
      "ORLEANS",

      // Census-designated places
      "COVENTRY",
      "GLOVER",
      "GREENSBORO",
      "GREENSBORO BEND",
      "IRASBURG",
      "LOWELL",
      "NEWPORT CENTER",
      "TROY",

      // Washington County ****************************************
      // Cities
      "BARRE",
      "BARRE CITY",
      "MONTPELIER",

      // Towns
      "BARRE TOWN",
      "BERLIN",
      "CABOT",
      "CALAIS",
      "DUXBURY",
      "EAST MONTPELIER",
      "FAYSTON",
      "MARSHFIELD",
      "MIDDLESEX",
      "MORETOWN",
      "NORTHFIELD",
      "PLAINFIELD",
      "ROXBURY",
      "WAITSFIELD",
      "WARREN",
      "WATERBURY",
      "WOODBURY",
      "WORCESTER",
      "VILLAGE",
      "MARSHFIELD",

      // Census-designated places
      "CABOT",
      "EAST BARRE",
      "EAST MONTPELIER",
      "GRANITEVILLE",
      "NORTHFIELD",
      "PLAINFIELD",
      "SOUTH BARRE",
      "WAITSFIELD",
      "WATERBURY",
      "WATERBURY CENTER",
      "WEBSTERVILLE",
      "WORCESTER",

      // Other unincorporated communities
      "ADAMANT",
      "EAST CALAIS",
      "EAST MONTPELIER CENTER",
      "EAST ROXBURY",
      "IRASVILLE",
      "NORTH MONTPELIER",
      "PUTNAMVILLE",
      "RIVERTON",
      "SOUTH NORTHFIELD",
      "SOUTH WOODBURY"

  };

  private static final Properties MISSPELLED_CITIES = buildCodeTable(new String[] {
      "HYDE PAR",     		"Hyde Park",
      "MORRISVILEL",      "Morrisville",
      "SOUTH BURINGTON",  "South Burlington"
  });
}