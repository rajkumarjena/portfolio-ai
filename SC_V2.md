1. reinvest Date, Reinvest Amount,  divi amount and Divi. Date column are not required, please remove 'Reinvest Date', 'Reinvest Amount', 'Divi amount' and 'Divi. Date' column from the Entry Grid. Also rename column 'Money Put In' to 'Amount' and 'Investment Type' to 'Type'
2. When Investment Type	is 'Rebalance' then Name(Invester name) is not required and it should be disabled in Entry Grid and value should be empty or null.
3. Add one more Type(investment type) as 'Dividend', when Type(investment type) is 'Dividend' then 'Invst. Date' and 'Amount' column should be enable and remaining field should be disabled for data entry in the Entry Grid. also Name should be empty or null in Entry Grid.
4. Make 'Realized Returns' and 'Current Returns' as editable text field in header where user need to enter its value from Small case portal from time to time in order to calculate Total Returns or Current Value.
5.  Add one more attribute in header called "Total Dividend', the value of 'Total Dividend' is sum of all 'Amount' in the 'Entry Grid' where Type is 'Dividend'. Please keep the attribute header in Order Like 'Realized Returns', 'Current Returns', "Total Dividend', 'Total Returns', 'Current Investment' and 'Current Value'
6. The Value of 'Total Returns' is sum of 'Realized Returns', 'Current Returns' and "Total Dividend'.
7. rename 'M. Put in + R.Invt' to 'Current Investment' in Entry Grid.
8. The value of 'Current Investment' as below
   a. For Entry grid row where Type(Investment type) is 'Rebalance' or 'Dividend' its value should be '0'
   b. For Entry grid row where Name is not empty or null, then sum of all Rebalance amount should be equally distributed to all non-null or empty names. example with calculation as below

   c. lets Raj has two investments investment-1's Amount is 100 and investment-2's Amount is 300
   d. same way Anju has two investments(investment-1's Amount is 200 and investment-2 is 400.
   e. now lets say total rebalance amount is 1000 rupees(sum of all amount where Type is Rebalance in Entry Grid)
   f. then Raj's current investment value for investment-1 will be 200, and Investment-2 will be 600
   g. same way Anju's investment-1's current investment value should be 400 and investment-2's current investment value should be 800.
   h. The mathematical calculation for Current Investment is Amount + (((sum of all rebalance amount)/(sum of all investment where name is not null) ) X multiply with amount on each row in Entry Grid)
   i. Investment amount refer to 'Money Put In' attribute which Renamed to 'Amount'.
9. Rename the 'Current Investment' Header attribute name to 'Total Current Investment' and its value is sum of all 'Current Investment' in Entry Grid.
10.  The Value of 'Current Value' is sum of 'Total Current Investment' and 'Current Returns'.
11. calculate value of 'current invt' column which is Current Investment  in 'Investment Summary by Investor' i.e for each name sum of all Current investment from Entry Grid like amount field is calculated now.
12. The value of 'Current Invt + Return'  in 'Investment Summary by Investor' should be calculated as ((Current Value from header)/(Total Current Investment from header)) multipy with 'Current Invt.' for for each row.
13. Round up all decimal values to double digits.