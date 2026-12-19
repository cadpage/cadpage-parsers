package net.anei.cadpage.parsers.SD;

import java.util.regex.Pattern;

import net.anei.cadpage.parsers.FieldProgramParser;
import net.anei.cadpage.parsers.MsgInfo.Data;

/**
 * Pennington County, SD
 */
public class SDPenningtonCountyBParser extends FieldProgramParser {

  public SDPenningtonCountyBParser() {
    super("PENNINGTON COUNTY", "SD",
          "SRC UNIT CALL CALL/SDS? ADDR/Z! PLACE! ADDR_EXT! INFO! INFO/N+? GPS1 GPS2 DATETIME2 EMPTY! END");
  }

  @Override
  public String getFilter() {
    return "noreply@penncosd.gov";
  }

  @Override
  public int getMapFlags() {
    return MAP_FLG_PREFER_GPS | MAP_FLG_SUPPR_LA;
  }

  @Override
  protected boolean parseMsg(String body, Data data) {
    return parseFields(body.split("\\|", -1), data);
  }

  @Override
  public Field getField(String name) {
    if (name.equals("UNIT")) return new MyUnitField();
    if (name.equals("CALL")) return new MyCallField();
    if (name.equals("ADDR")) return new MyAddressField();
    if (name.equals("PLACE")) return new MyPlaceField();
    if (name.equals("ADDR_EXT")) return new MyAddressExtField();
    if (name.equals("INFO")) return new MyInfoField();
    if (name.equals("DATETIME1")) return new SkipField("\\d\\d/\\d\\d/\\d\\d \\d\\d:\\d\\d:\\d\\d", true);
    if (name.equals("DATETIME2")) return new DateTimeField("\\d\\d/\\d\\d/\\d\\d \\d\\d:\\d\\d", true);
    if (name.equals("NONE")) return new SkipField("None", true);
    return super.getField(name);
  }

  private static final Pattern UNIT_DELIM_PTN = Pattern.compile(" *; *");
  private class MyUnitField extends UnitField {
    @Override
    public void parse(String field, Data data) {
      field = UNIT_DELIM_PTN.matcher(field).replaceAll(",").replace(' ', '_');
      super.parse(field, data);
    }
  }

  private class MyCallField extends CallField {
    @Override
    public void parse(String field, Data data) {
      if (field.equals(data.strCall))return;
      super.parse(field, data);
    }
  }

  private class MyAddressField extends AddressField {
    @Override
    public void parse(String field, Data data) {

      // This gets tricky.  The ADDR_EXT field is a decision field
      // that will get parsed before this ADDR field, so we have to
      // deal with any address extension that has already been place in
      // the address field
      String ext = data.strAddress;
      data.strAddress = "";
      super.parse(field, data);
      data.strAddress = append(data.strAddress, " ", ext);
    }
  }

  private class MyPlaceField extends PlaceField {
    @Override
    public void parse(String field, Data data) {

      // Same problem as the address field.  And place name
      // identified by ADDR_EXT field has already been parsed
      data.strPlace = append(field, " - ", data.strPlace);
    }
  }

  private static final Pattern BOUND_PTN = Pattern.compile("[NSEW]B");

  private class MyAddressExtField extends Field {
    @Override
    public boolean canFail() {
      return true;
    }

    @Override
    public boolean checkParse(String field, Data data) {
      if (field.equals("None")) return true;
      int pt = field.indexOf("//");
      if (pt >= 0) field = field.substring(0,pt).trim();
      if (BOUND_PTN.matcher(field).matches()) {
        data.strAddress = field;
        return true;
      }
      if (field.equalsIgnoreCase("MEDIAN")) {
        data.strPlace = field;
        return true;
      }

      return false;
    }

    @Override
    public void parse(String field, Data data) {
      if (!checkParse(field, data)) {
        data.strPlace = field;
      }
    }

    @Override
    public String getFieldNames() {
      return "ADDR PLACE";
    }

  }

  private static final Pattern INFO_DATETIME_PTN = Pattern.compile("\\d\\d/\\d\\d/\\d\\d \\d\\d:\\d\\d:\\d\\d");
  private static final Pattern INFO_X_PTN = Pattern.compile(".*\\band.*\\)");
  private static final Pattern INFO_PHONE_PTN = Pattern.compile("\\(\\d{3}\\) ?\\d{3}-\\d{4}");
  private static final Pattern INFO_BRK_PTN = Pattern.compile("[; ]*\\b\\d\\d/\\d\\d/\\d\\d \\d\\d:\\d\\d:\\d\\d - *");

  private class MyInfoField extends InfoField {
    @Override
    public void parse(String field, Data data) {
      if (field.equals("None") || field.isEmpty()) return;
      if (INFO_DATETIME_PTN.matcher(field).matches()) return;
      if (data.strCross.isEmpty() && INFO_X_PTN.matcher(field).matches()) {
        data.strCross = field;
      } else if (INFO_PHONE_PTN.matcher(field).matches()) {
        data.strPhone = append(data.strPhone, " / ", field);
      } else {
        field = INFO_BRK_PTN.matcher(field).replaceAll("\n").trim();
        super.parse(field, data);
      }
    }

    @Override
    public String getFieldNames() {
      return "INFO X PHONE";
    }
  }
}
