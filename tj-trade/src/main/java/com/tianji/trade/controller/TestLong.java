package com.tianji.trade.controller;

public class TestLong {
    public static void main(String[] args) {
        //Long 比较时如果 在-128~127之间  可以使用==/!=判断
        //Long底层源码有静态内部类LongCache，整了一个cache[]数组缓存的就是-128~127，只要是这个区间内相同数据就是同一个对象
        //还有valueOf方法，把基本类型转换为包装类，有if判断在-128~127区间内的数据会从cache[]数组中获取，范围外就是new新对象
        //new新对象的话，两个地址肯定就不一样，所以不能用==/!=判断
        Long userId = -129L;  //自动装箱，调用的就是valueOf方法
        Long userId2 = -129L;
        System.out.println(userId == userId2);
    }
}
