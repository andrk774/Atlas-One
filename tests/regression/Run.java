import org.junit.runner.*;
import org.junit.runner.notification.*;
public final class Run{
 public static void main(String[] args)throws Exception{
  JUnitCore core=new JUnitCore();
  core.addListener(new RunListener(){
   boolean fail;
   public void testStarted(Description d){fail=false;}
   public void testFailure(Failure f){fail=true;System.out.println("FAIL "+f.getDescription().getMethodName());System.out.println(f.getTrace());}
   public void testAssumptionFailure(Failure f){fail=true;System.out.println("SKIPPED "+f);}
   public void testFinished(Description d){if(!fail)System.out.println("PASS "+d.getMethodName());}
  });
  Result r=core.run(Class.forName(args[0])); System.out.println("TOTAL "+r.getRunCount()+" FAILURES "+r.getFailureCount());
  System.exit(r.wasSuccessful()&&r.getRunCount()>0?0:1);
 }
}
