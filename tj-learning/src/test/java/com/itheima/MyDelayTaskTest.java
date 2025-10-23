package com.itheima;

import java.util.Calendar;
import java.util.Date;
import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;

public class MyDelayTaskTest implements Delayed {

    //任务的执行时间
    private int executeTime = 0;  //代表元素执行时间
    private String name;  //代表元素名称

    /**
     * 构造方法
     * @param delay 元素延迟多久执行
     * @param name 元素名称
     */
    public MyDelayTaskTest(int delay, String name) {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.SECOND, delay);
        this.executeTime = (int)(calendar.getTimeInMillis() / 1000);
        this.name = name;
    }

    /**
     * 获取元素在队列中的剩余时间
     * @param unit the time unit
     * @return 元素在队列中的剩余时间
     */
    @Override
    public long getDelay(TimeUnit unit) {
        Calendar calendar = Calendar.getInstance();
        return executeTime - (calendar.getTimeInMillis() / 1000);
    }

    /**
     * 元素排序
     * @param o the object to be compared.
     * @return 0表示两个元素时间相同，正数表示o1比o2要大，负数表示o1比o2要小
     */
    @Override
    public int compareTo(Delayed o) {
        long val = getDelay(TimeUnit.NANOSECONDS) - o.getDelay(TimeUnit.NANOSECONDS);
        return val == 0 ? 0 : (val < 0 ? -1 : 1);
    }

    @Override
    public String toString() {
        return "MyDelayTask{" +
                "executeTime=" + executeTime +
                ",name='" + name + '\'' +
                '}';
    }

    public static void main(String[] args) throws InterruptedException {
        DelayQueue<MyDelayTaskTest> queue = new DelayQueue<>();

        queue.add(new MyDelayTaskTest(10, "李四"));  //李四任务10秒后执行
        queue.add(new MyDelayTaskTest(5, "张三"));  //张三任务5秒后执行
        queue.add(new MyDelayTaskTest(15, "王五"));  //王五任务15秒后执行

        System.out.println(new Date() + " start consume ");
        while (!queue.isEmpty()) {
            //MyDelayTaskTest delayedTask = queue.poll();  //从队列中拉取元素，poll是非阻塞方法
            MyDelayTaskTest delayedTask = queue.take();  //从队列中拉取元素，take是阻塞方法
            System.out.println(new Date() + " consume task " + delayedTask);
            //每隔一秒消费一次
            try {
                Thread.sleep(1000);
            }catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
        /**
         * 打印顺序是按任务的执行时间(poll方法)
         * Sun Sep 21 10:11:37 CST 2025 start consume
         * Sun Sep 21 10:11:37 CST 2025 consume task null
         * Sun Sep 21 10:11:38 CST 2025 consume task null
         * Sun Sep 21 10:11:39 CST 2025 consume task null
         * Sun Sep 21 10:11:40 CST 2025 consume task null
         * Sun Sep 21 10:11:41 CST 2025 consume task null
         * Sun Sep 21 10:11:42 CST 2025 consume task MyDelayTask{executeTime=1758420702,name='张三'}
         * Sun Sep 21 10:11:43 CST 2025 consume task null
         * Sun Sep 21 10:11:44 CST 2025 consume task null
         * Sun Sep 21 10:11:45 CST 2025 consume task null
         * Sun Sep 21 10:11:46 CST 2025 consume task null
         * Sun Sep 21 10:11:47 CST 2025 consume task MyDelayTask{executeTime=1758420707,name='李四'}
         * Sun Sep 21 10:11:48 CST 2025 consume task null
         * Sun Sep 21 10:11:49 CST 2025 consume task null
         * Sun Sep 21 10:11:50 CST 2025 consume task null
         * Sun Sep 21 10:11:51 CST 2025 consume task null
         * Sun Sep 21 10:11:52 CST 2025 consume task MyDelayTask{executeTime=1758420712,name='王五'}
         */

        /**
         * 打印顺序是按任务的执行时间(take方法)
         * Sun Sep 21 10:13:15 CST 2025 start consume
         * Sun Sep 21 10:13:20 CST 2025 consume task MyDelayTask{executeTime=1758420800,name='张三'}
         * Sun Sep 21 10:13:25 CST 2025 consume task MyDelayTask{executeTime=1758420805,name='李四'}
         * Sun Sep 21 10:13:30 CST 2025 consume task MyDelayTask{executeTime=1758420810,name='王五'}
         */
    }
}
