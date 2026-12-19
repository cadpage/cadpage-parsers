package net.anei.cadpage.parsers.NJ;

import net.anei.cadpage.parsers.FieldProgramParser;
import net.anei.cadpage.parsers.MsgInfo.Data;

public class NJCumberlandCountyCParser extends FieldProgramParser {

  public NJCumberlandCountyCParser() {
    super("CUMBERLAND COUNTY", "NJ",
          "CFS_Type:CALL! Incident_Number:ID! Stations_/_Units:UNIT! Common_Name:PLACE! Address:ADDRCITYST! Town_Code:SKIP! " +
              "High_Cross:X! Low_Cross:X! GPS! Fire_Zone:MAP! EMS_Zone:MAP/L! Comments:INFO! INFO/N+ Caller:NAME! Phone:PHONE! Alarm_Level:PRI! Time_Out:SKIP! END");
  }

  @Override
  public String getFilter() {
    return "ccnotification@infoshare.cloud,8568561930";
  }

  @Override
  public int getMapFlags() {
    return MAP_FLG_PREFER_GPS;
  }

  @Override
  protected boolean parseMsg(String body, Data data) {
    body = body.replace(" Low Cross:", "\nLow Cross:");
    return parseFields(body.split("\n"), data);
  }

  @Override
  public Field getField(String name) {
    if (name.equals("ADDRCITYST")) return new MyAddressCityStateField();
    if (name.equals("X")) return new MyCrossField();
    if (name.equals("GPS")) return new GPSField("Lat:.* Lon:.*", true);
    if (name.equals("PRI")) return new PriorityField("Alarm *(.*)", false);
    return super.getField(name);
  }

  private class MyAddressCityStateField extends AddressCityStateField {
    @Override
    public void parse(String field, Data data) {
      super.parse(field, data);
      int pt = data.strAddress.indexOf(',');
      if (pt >= 0) {
        data.strApt = append(data.strApt, "-", data.strAddress.substring(pt+1).trim().replace('&', '/'));
        data.strAddress = data.strAddress.substring(0,pt).trim();
      }
    }
  }

  private class MyCrossField extends CrossField {
    @Override
    public void parse(String field, Data data) {
      int pt = field.indexOf('&');
      if (pt >= 0) {
        String x1 = field.substring(0,pt).trim();
        String x2 = field.substring(pt+1).trim();
        if (x1.equals(x2)) field = x1;
        else field = append(x1, ", ", x2);
      }
      super.parse(field, data);
    }
  }
}
