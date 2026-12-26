package net.anei.cadpage.parsers.MN;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.MsgInfo.Data;
import net.anei.cadpage.parsers.FieldProgramParser;

public class MNNoblesCountyParser extends FieldProgramParser {

  public MNNoblesCountyParser() {
    super(CITY_LIST, "NOBLES COUNTY", "MN",
          "ID! Location:ADDRCITYST! Loc._Details:INFO! Coordinates:GPS! Call_Notes:INFO/N!");
  }

  @Override
  public String getFilter() {
    return "noreply@co.nobles.mn.us";
  }

  @Override
  public int getMapFlags() {
    return MAP_FLG_PREFER_GPS;
  }

  private static final Pattern DATE_TIME_CALL_PTN = Pattern.compile("(\\d\\d/\\d\\d/\\d\\d) +(\\d\\d:\\d\\d:\\d\\d) \\* *(.*)");
  private static final Pattern MASTER = Pattern.compile("([^,]+), *([A-Za-z ]*), *([A-Z]{2})(?: +(\\d{5}))?\\b *(.*)");

  @Override
  protected boolean parseMsg(String subject, String body, Data data) {
    if (subject.isEmpty()) return false;
    Matcher match = DATE_TIME_CALL_PTN.matcher(subject);
    if (match.matches()) {
      data.strDate = match.group(1);
      data.strTime = match.group(2);
      data.strCall =  match.group(3);
    } else {
      data.strCall = subject;
    }

    if (body.startsWith("CFS# ")) {
      return super.parseMsg(body, data);
    }

    else {
      setFieldList("ADDR PLACE APT CITY ST INFO");
      match = MASTER.matcher(body);
      if (match.matches()) {
        parseAddress(match.group(1).trim(), data);
        String city = match.group(2);
        data.strState = match.group(3);
        String zip = match.group(4);
        data.strSupp = match.group(5);
        if (city.isEmpty() && zip != null) city = zip;
        data.strCity = city;
        return true;
      }

      else {
        int pt = body.indexOf(',');
        if (pt >= 0) {
          parseAddress(body.substring(0,pt).trim(), data);
          body = body.substring(pt+1).trim();
          parseAddress(StartType.START_ADDR, FLAG_ONLY_CITY, body, data);
        } else {
          parseAddress(StartType.START_ADDR, 0, body, data);
        }
        data.strSupp = getLeft();
        return !data.strDate.isEmpty() || !data.strCity.isEmpty();
      }
    }
  }

  @Override
  public String getProgram() {
    return "DATE TIME CALL " + super.getProgram();
  }

  @Override
  public Field getField(String name) {
    if (name.equals("ID")) return new IdField("CFS# +(.*)", true);
    if (name.equals("INFO")) return new MyInfoField();
    return super.getField(name);
  }

  private static final Pattern INFO_BRK_PTN = Pattern.compile("[; ]*\\b\\d\\d/\\d\\d/\\d\\d \\d\\d:\\d\\d:\\d\\d - *");
  private class MyInfoField extends InfoField {
    @Override
    public void parse(String field, Data data) {
      field = INFO_BRK_PTN.matcher(field).replaceAll("\n").trim();
      data.strSupp = append(data.strSupp, "\n", field);
    }
  }

  private static final String[] CITY_LIST = new String[] {

      // Cities
      "ADRIAN",
      "BIGELOW",
      "BREWSTER",
      "DUNDEE",
      "ELLSWORTH",
      "KINBRAE",
      "LISMORE",
      "ROUND LAKE",
      "RUSHMORE",
      "WILMONT",
      "WORTHINGTON",

      // Census-designated place
      "LEOTA",

      // Unincorporated communities
      "ORG",
      "PFINGSTEN",
      "RANSOM",
      "READING",
      "ST KILIAN",

      // Townships
      "BIGELOW TWP",
      "BLOOM TWP",
      "DEWALD TWP",
      "ELK TWP",
      "GRAHAM LAKES TWP",
      "GRAND PRAIRIE TWP",
      "HERSEY TWP",
      "INDIAN LAKE TWP",
      "LARKIN TWP",
      "LEOTA TWP",
      "LISMORE TWP",
      "LITTLE ROCK TWP",
      "LORAIN TWP",
      "OLNEY TWP",
      "RANSOM TWP",
      "SEWARD TWP",
      "SUMMIT LAKE TWP",
      "WESTSIDE TWP",
      "WILMONT TWP",
      "WORTHINGTON TWP"
  };

}
